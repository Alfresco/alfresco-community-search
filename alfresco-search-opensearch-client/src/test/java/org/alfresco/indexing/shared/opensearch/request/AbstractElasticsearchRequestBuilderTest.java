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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.opensearch.client.json.JsonpSerializable;
import org.opensearch.client.json.jackson.JacksonJsonpMapper;
import org.opensearch.client.opensearch.core.bulk.BulkOperation;

import org.alfresco.indexing.shared.ElasticsearchProperties;
import org.alfresco.indexing.shared.TestContentDerivedFieldsProvider;
import org.alfresco.indexing.shared.extractor.EncodedFieldsExtractor;
import org.alfresco.repo.event.v1.model.EventData;
import org.alfresco.repo.event.v1.model.NodeResource;
import org.alfresco.repo.event.v1.model.RepoEvent;

class AbstractElasticsearchRequestBuilderTest
{
    private static final long TIMESTAMP = 1000L;

    private final ElasticsearchProperties properties = mock();

    @Test
    @DisplayName("the live-indexing clear removes the provider's derived fields, without a scripted upsert")
    void contentExclusionRemovesDerivedFields()
    {
        when(properties.getIndexName()).thenReturn("index");
        var builder = new ClearingBuilder(properties, TestContentDerivedFieldsProvider.returning(Map.of()));

        String operation = serialize(builder.clear(nodeEvent("node")));

        assertThat(operation)
                .contains("remove('DERIVED_A')")
                .contains("remove('DERIVED_B')")
                .doesNotContain("scripted_upsert");
    }

    private static RepoEvent<?> nodeEvent(String id)
    {
        return RepoEvent.builder()
                .setData(EventData.builder().setResource(NodeResource.builder().setId(id).build()).build())
                .build();
    }

    private static final class ClearingBuilder extends AbstractElasticsearchRequestBuilder
    {
        ClearingBuilder(ElasticsearchProperties properties, ContentDerivedFieldsProvider provider)
        {
            super(properties, mock(EncodedFieldsExtractor.class), provider);
        }

        BulkOperation clear(RepoEvent<?> event)
        {
            return createContentExclusionRequest(event, TIMESTAMP, TIMESTAMP);
        }
    }

    private static String serialize(BulkOperation operation)
    {
        var mapper = new JacksonJsonpMapper();
        var result = new StringBuilder(write(mapper, operation));
        operation.update()._serializables().forEachRemaining(payload -> {
            if (payload instanceof JsonpSerializable serializable)
            {
                result.append(write(mapper, serializable));
            }
        });
        return result.toString();
    }

    private static String write(JacksonJsonpMapper mapper, JsonpSerializable serializable)
    {
        var writer = new StringWriter();
        try (var generator = mapper.jsonProvider().createGenerator(writer))
        {
            serializable.serialize(generator, mapper);
        }
        return writer.toString();
    }
}
