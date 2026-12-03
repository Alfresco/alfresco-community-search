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

import static java.util.stream.Collectors.toSet;
import static java.util.stream.Collectors.toUnmodifiableSet;

import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CM_CONTENT_TR_EX;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CM_CONTENT_TR_STATUS;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CONTENT_ATTRIBUTE_NAME;
import static org.alfresco.elasticsearch.shared.ElasticsearchConstants.CONTENT_INDEXING_LAST_UPDATE;
import static org.alfresco.elasticsearch.shared.translator.AlfrescoQualifiedNameTranslator.encode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.alfresco.indexing.shared.opensearch.command.ContentClearCmd;
import org.alfresco.indexing.shared.opensearch.command.ContentIndexCmd;

/**
 * The content fields of a node: {@code cm:content}, its transform status and error, and the {@link ContentDerivedFieldsProvider#fieldNames()}.
 */
final class ContentFields
{
    private static final String ENCODED_CONTENT_TEXT = encode(CONTENT_ATTRIBUTE_NAME);
    private static final String ENCODED_TR_STATUS = encode(CM_CONTENT_TR_STATUS);
    private static final String ENCODED_TR_EX = encode(CM_CONTENT_TR_EX);
    private static final Set<String> TEXT_AND_TRANSFORM_FIELDS = Set.of(ENCODED_CONTENT_TEXT, ENCODED_TR_STATUS, ENCODED_TR_EX);
    private static final Set<String> RESERVED_FIELDS = Stream.concat(TEXT_AND_TRANSFORM_FIELDS.stream(), Stream.of(CONTENT_INDEXING_LAST_UPDATE))
            .collect(toUnmodifiableSet());

    private final ContentDerivedFieldsCalculator derivedFieldsCalculator;
    private final Set<String> fieldNames;

    ContentFields(ContentDerivedFieldsProvider derivedFieldsProvider)
    {
        this.derivedFieldsCalculator = new ContentDerivedFieldsCalculator(derivedFieldsProvider);
        Set<String> derivedFieldNames = requireNoReservedFields(derivedFieldsCalculator.fieldNames());
        this.fieldNames = Stream.concat(TEXT_AND_TRANSFORM_FIELDS.stream(), derivedFieldNames.stream()).collect(toUnmodifiableSet());
    }

    private static Set<String> requireNoReservedFields(Set<String> derivedFieldNames)
    {
        Set<String> reserved = derivedFieldNames.stream().filter(RESERVED_FIELDS::contains).collect(toSet());
        if (!reserved.isEmpty())
        {
            throw new IllegalArgumentException("Content derived fields must not include " + reserved);
        }
        return derivedFieldNames;
    }

    /**
     * @return the encoded names of the fields owned by the {@link ContentDerivedFieldsProvider}; empty for {@link ContentDerivedFieldsProvider#NONE}
     */
    Set<String> derivedFieldNames()
    {
        return derivedFieldsCalculator.fieldNames();
    }

    /**
     * The fields a content write assigns.
     * <p>
     * The indexed text assigns {@code cm:content} and the derived fields the provider returns for it. A transform failure assigns the transform status and error. Both also assign the content timestamp.
     *
     * @param cmd
     *            the content write
     * @return a map of encoded field names to values
     */
    Map<String, Object> toAssign(ContentIndexCmd cmd)
    {
        Map<String, Object> fields = switch (cmd.scriptType())
        {
        case TEXT_SCRIPT -> textFields(cmd);
        case EXCEPTION_SCRIPT -> transformFailureFields(cmd);
        };
        fields.put(CONTENT_INDEXING_LAST_UPDATE, cmd.updateTime());
        return fields;
    }

    /**
     * The fields a clear assigns.
     *
     * @param clear
     *            the clear of an excluded node
     * @return a map of encoded field names to values
     */
    Map<String, Object> toAssign(ContentClearCmd clear)
    {
        return Map.of(CONTENT_INDEXING_LAST_UPDATE, clear.contentTimestamp());
    }

    /**
     * The fields a write removes: every content field it does not assign, so no stale content, transform status or derived value is kept.
     *
     * @param assigned
     *            the fields the write assigns, as returned by {@code toAssign}
     * @return the encoded names of the content fields to remove; never includes the content timestamp
     */
    Set<String> toRemove(Map<String, Object> assigned)
    {
        Set<String> fields = new HashSet<>(fieldNames);
        fields.removeAll(assigned.keySet());
        return fields;
    }

    private Map<String, Object> textFields(ContentIndexCmd cmd)
    {
        Map<String, Object> fields = new HashMap<>(derivedFieldsCalculator.calculate(cmd.id(), cmd.contentText()));
        fields.put(ENCODED_CONTENT_TEXT, cmd.contentText());
        return fields;
    }

    private Map<String, Object> transformFailureFields(ContentIndexCmd cmd)
    {
        Map<String, Object> fields = new HashMap<>();
        fields.put(ENCODED_TR_STATUS, cmd.transformationStatus());
        fields.put(ENCODED_TR_EX, cmd.transformationError());
        return fields;
    }
}
