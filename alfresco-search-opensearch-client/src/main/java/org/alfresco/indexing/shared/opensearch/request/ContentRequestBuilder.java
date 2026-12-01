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

import static java.util.stream.Collectors.toUnmodifiableMap;

import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CM_CONTENT_TR_EX;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CM_CONTENT_TR_STATUS;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CONTENT_ATTRIBUTE_NAME;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CONTENT_INDEXING_LAST_UPDATE;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.ScriptType.TEXT_SCRIPT;
import static org.alfresco.elasticsearch.shared.translator.AlfrescoQualifiedNameTranslator.encode;
import static org.alfresco.indexing.shared.utils.EsScriptUtils.contentUpsertScriptSource;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import lombok.extern.slf4j.Slf4j;
import org.opensearch.client.opensearch.core.UpdateRequest;
import org.opensearch.client.opensearch.core.bulk.BulkOperation;
import org.opensearch.client.opensearch.core.bulk.UpdateOperation;

import org.alfresco.indexing.shared.ElasticsearchProperties;
import org.alfresco.indexing.shared.opensearch.command.ContentClearCmd;
import org.alfresco.indexing.shared.opensearch.command.ContentIndexCmd;
import org.alfresco.indexing.shared.utils.EsScriptUtils;

@Slf4j
public class ContentRequestBuilder
{
    private static final String ENCODED_TR_STATUS = encode(CM_CONTENT_TR_STATUS);
    private static final String ENCODED_TR_EX = encode(CM_CONTENT_TR_EX);
    private static final String ENCODED_CONTENT_TEXT = encode(CONTENT_ATTRIBUTE_NAME);
    private final ElasticsearchProperties elasticsearchProperties;
    private final ContentDerivedFieldsProvider derivedFieldsProvider;
    private final Set<String> derivedFieldNames;

    /**
     * @param elasticsearchProperties
     *            properties for the OpenSearch connection and index configuration
     * @param derivedFieldsProvider
     *            provider of fields derived from the content text; {@link ContentDerivedFieldsProvider#NONE} when there are none
     */
    public ContentRequestBuilder(ElasticsearchProperties elasticsearchProperties, ContentDerivedFieldsProvider derivedFieldsProvider)
    {
        this.elasticsearchProperties = elasticsearchProperties;
        this.derivedFieldsProvider = Objects.requireNonNull(derivedFieldsProvider, "derivedFieldsProvider");
        this.derivedFieldNames = Set.copyOf(derivedFieldsProvider.fieldNames());
        log.debug("Registered ContentRequestBuilder with content derived fields: {}", derivedFieldNames);
    }

    public UpdateRequest<?, ?> createUpsertRequest(ContentIndexCmd contentIndexCmd)
    {
        Map<String, Object> derivedFields = calculateDerivedFields(contentIndexCmd);
        Map<String, Object> fieldsToUpsert = buildFieldsMapping(contentIndexCmd, derivedFields);
        String scriptSource = buildUpsertScript(contentIndexCmd, derivedFields.keySet());
        var script = EsScriptUtils.buildInlineScript(fieldsToUpsert, scriptSource);
        return new UpdateRequest.Builder<>()
                .index(elasticsearchProperties.getIndexName())
                .retryOnConflict(elasticsearchProperties.getRetryOnConflict())
                .id(contentIndexCmd.id())
                .upsert(fieldsToUpsert)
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
        Map<String, Object> fieldsToUpsert = Map.of(CONTENT_INDEXING_LAST_UPDATE, clear.contentTimestamp());
        return new BulkOperation.Builder().update(new UpdateOperation.Builder<>()
                .index(elasticsearchProperties.getIndexName())
                .retryOnConflict(elasticsearchProperties.getRetryOnConflict())
                .id(clear.id())
                .scriptedUpsert(true)
                .upsert(fieldsToUpsert)
                .script(EsScriptUtils.contentExclusionScript(fieldsToUpsert, clear.conflictCutoff(), derivedFieldNames))
                .build()).build();
    }

    /**
     * Calculates the fields derived from the content text: only owned fields with a value. If the provider fails, nothing is derived, so its fields are removed and the content is still indexed.
     */
    private Map<String, Object> calculateDerivedFields(ContentIndexCmd contentIndexCmd)
    {
        if (contentIndexCmd.scriptType() != TEXT_SCRIPT)
        {
            return Map.of();
        }

        try
        {
            return derivedFieldsProvider.fieldsFor(contentIndexCmd.contentText())
                    .entrySet()
                    .stream()
                    .filter(field -> field.getValue() != null && derivedFieldNames.contains(field.getKey()))
                    .collect(toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        }
        catch (RuntimeException e)
        {
            log.warn("Unable to derive content fields for node {}; the content is indexed without them", contentIndexCmd.id(), e);
            return Map.of();
        }
    }

    private Map<String, Object> buildFieldsMapping(ContentIndexCmd contentIndexCmd, Map<String, Object> derivedFields)
    {
        Map<String, Object> fields = new HashMap<>();

        fields.put(CONTENT_INDEXING_LAST_UPDATE, contentIndexCmd.updateTime());

        switch (contentIndexCmd.scriptType())
        {
        case EXCEPTION_SCRIPT -> {
            fields.put(ENCODED_TR_STATUS, contentIndexCmd.transformationStatus());
            fields.put(ENCODED_TR_EX, contentIndexCmd.transformationError());
        }
        case TEXT_SCRIPT -> {
            fields.put(ENCODED_CONTENT_TEXT, contentIndexCmd.contentText());
            fields.putAll(derivedFields);
        }
        }
        return fields;
    }

    private String buildUpsertScript(ContentIndexCmd contentIndexCmd, Set<String> derivedFieldNamesToAssign)
    {
        return switch (contentIndexCmd.scriptType())
        {
        case EXCEPTION_SCRIPT -> {
            var encodedFieldNamesToAssign = Set.of(CONTENT_INDEXING_LAST_UPDATE, ENCODED_TR_STATUS, ENCODED_TR_EX);
            var encodedFieldNamesToRemove = new HashSet<>(derivedFieldNames);
            encodedFieldNamesToRemove.add(ENCODED_CONTENT_TEXT);
            yield contentUpsertScriptSource(encodedFieldNamesToAssign, encodedFieldNamesToRemove);
        }
        case TEXT_SCRIPT -> {
            var encodedFieldNamesToAssign = new HashSet<>(derivedFieldNamesToAssign);
            encodedFieldNamesToAssign.add(CONTENT_INDEXING_LAST_UPDATE);
            encodedFieldNamesToAssign.add(ENCODED_CONTENT_TEXT);
            var encodedFieldNamesToRemove = new HashSet<>(derivedFieldNames);
            encodedFieldNamesToRemove.removeAll(derivedFieldNamesToAssign);
            encodedFieldNamesToRemove.add(ENCODED_TR_STATUS);
            encodedFieldNamesToRemove.add(ENCODED_TR_EX);
            yield contentUpsertScriptSource(encodedFieldNamesToAssign, encodedFieldNamesToRemove);
        }
        };
    }
}
