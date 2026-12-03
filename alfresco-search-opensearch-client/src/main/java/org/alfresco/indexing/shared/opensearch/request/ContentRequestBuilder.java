/*
 * #%L
 * Alfresco Search Community :: OpenSearch Client
 * %%
 * Copyright (C) 2026 Alfresco Software Limited
 * %%
 * This file is part of the Alfresco software.
 * If the software was purchased under a paid Alfresco license, the terms of
 * the paid license agreement will prevail.  Otherwise, the software is
 * provided under the following open source license terms:
 *
 * Alfresco is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Alfresco is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Alfresco. If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */

package org.alfresco.indexing.shared.opensearch.request;

import static org.alfresco.indexing.shared.utils.EsScriptUtils.contentUpsertScriptSource;

import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.opensearch.client.opensearch.core.UpdateRequest;
import org.opensearch.client.opensearch.core.bulk.BulkOperation;
import org.opensearch.client.opensearch.core.bulk.UpdateOperation;

import org.alfresco.indexing.shared.ElasticsearchProperties;
import org.alfresco.indexing.shared.opensearch.command.ContentClearCmd;
import org.alfresco.indexing.shared.opensearch.command.ContentIndexCmd;
import org.alfresco.indexing.shared.utils.EsScriptUtils;

/**
 * Builds the requests that write a node's content fields. {@link ContentFields} decides which fields each write assigns and removes.
 */
@Slf4j
public class ContentRequestBuilder
{
    private final ElasticsearchProperties elasticsearchProperties;
    private final ContentFields contentFields;

    /**
     * @param derivedFieldsProvider
     *            provider of fields derived from the content text; {@link ContentDerivedFieldsProvider#NONE} when there are none
     */
    public ContentRequestBuilder(ElasticsearchProperties elasticsearchProperties, ContentDerivedFieldsProvider derivedFieldsProvider)
    {
        this.elasticsearchProperties = elasticsearchProperties;
        this.contentFields = new ContentFields(derivedFieldsProvider);
        log.debug("Registered ContentRequestBuilder with content derived fields: {}", contentFields.derivedFieldNames());
    }

    public UpdateRequest<?, ?> createUpsertRequest(ContentIndexCmd cmd)
    {
        Map<String, Object> fields = contentFields.toAssign(cmd);
        String source = contentUpsertScriptSource(fields.keySet(), contentFields.toRemove(fields));
        var script = EsScriptUtils.buildInlineScript(fields, source);
        return new UpdateRequest.Builder<>()
                .index(elasticsearchProperties.getIndexName())
                .retryOnConflict(elasticsearchProperties.getRetryOnConflict())
                .id(cmd.id())
                .upsert(fields)
                .script(script)
                .build();
    }

    /**
     * Clears the content fields of an excluded node. Used by the content stage, which runs even when metadata indexing is switched off and so is the only thing that can clear in that configuration.
     * <p>
     * {@code contentTimestamp} is what gets stored. Content indexed after {@code conflictCutoff} is newer than the exclusion and is left alone.
     * <p>
     * Built with {@code scriptedUpsert}, so the script also runs when the document is missing. It runs against the upsert document, and decides whether the document is created.
     */
    public BulkOperation createExclusionBulkOperation(ContentClearCmd clear)
    {
        Map<String, Object> fields = contentFields.toAssign(clear);
        return new BulkOperation.Builder().update(new UpdateOperation.Builder<>()
                .index(elasticsearchProperties.getIndexName())
                .retryOnConflict(elasticsearchProperties.getRetryOnConflict())
                .id(clear.id())
                .scriptedUpsert(true)
                .upsert(fields)
                .script(EsScriptUtils.contentExclusionScript(fields, clear.conflictCutoff(), contentFields.toRemove(fields)))
                .build()).build();
    }
}
