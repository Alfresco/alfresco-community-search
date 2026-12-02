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

import java.util.Map;
import java.util.Set;

/**
 * Provides index fields derived from a document's extracted text.
 * <p>
 * The fields are written in the same scripted upsert as the content text, and the provider owns them: {@link ContentRequestBuilder} writes the fields returned by {@link #fieldsFor(String)} and removes every other field listed in {@link #fieldNames()}, also when the content is removed or its transformation fails. A document therefore never keeps derived fields that do not belong to its current content.
 * <p>
 * At most one implementation is registered as a Spring bean. Without one, {@link #NONE} is used and the content is indexed exactly as before.
 */
/**
 * Provides index fields derived from a document's extracted text.
 * <p>
 * The provider owns the fields listed in {@link #fieldNames()}. They are written in the same scripted upsert as the content text and removed with it:
 * <ul>
 * <li>when the text is indexed, the fields returned by {@link #fieldsFor(String)} are written and every other owned field is removed;</li>
 * <li>when the transformation fails or the content is excluded from indexing, every owned field is removed.</li>
 * </ul>
 * A document therefore never keeps derived fields that do not belong to its current content.
 * <p>
 * Contract:
 * <ul>
 * <li>{@link #fieldNames()} is read once and must not change.</li>
 * <li>{@link #fieldsFor(String)} returns some or all of the owned fields, each with a non-null value, or an empty map for none.</li>
 * <li>Implementations must be thread-safe and deterministic: the same text gives the same fields.</li>
 * </ul>
 * The contract is enforced: a result that breaks it, or an exception, is logged and treated as no fields, so the content is still indexed and the owned fields are removed.
 * <p>
 * At most one implementation is registered as a Spring bean. Without one, {@link #NONE} is used and the content is indexed exactly as before.
 */
public interface ContentDerivedFieldsProvider
{
    /**
     * Provides no derived fields and owns none.
     */
    ContentDerivedFieldsProvider NONE = new ContentDerivedFieldsProvider() {
        @Override
        public Set<String> fieldNames()
        {
            return Set.of();
        }

        @Override
        public Map<String, Object> fieldsFor(String contentText)
        {
            return Map.of();
        }

        @Override
        public String toString()
        {
            return "ContentDerivedFieldsProvider.NONE";
        }
    };

    /**
     * @return the encoded index field names owned by this provider
     */
    Set<String> fieldNames();

    /**
     * @param contentText
     *            the extracted text of the document, never {@code null}
     * @return the encoded field names and values to write, a subset of {@link #fieldNames()}; an empty map when no fields should be written (for example when the feature is disabled or the text gives no value)
     */
    Map<String, Object> fieldsFor(String contentText);
}
