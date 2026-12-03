/*-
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
package org.alfresco.indexing.shared;

import java.util.Map;
import java.util.Set;

import org.alfresco.indexing.shared.opensearch.request.ContentDerivedFieldsProvider;

@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class TestContentDerivedFieldsProvider implements ContentDerivedFieldsProvider
{
    public static final String DERIVED_A = "DERIVED_A";
    public static final String DERIVED_B = "DERIVED_B";
    private static final Set<String> OWNED_FIELD_NAMES = Set.of(DERIVED_A, DERIVED_B);

    private final Map<String, Object> fields;
    private final boolean failing;

    private TestContentDerivedFieldsProvider(Map<String, Object> fields, boolean failing)
    {
        this.fields = fields;
        this.failing = failing;
    }

    public static TestContentDerivedFieldsProvider returningBoth()
    {
        return returning(Map.of(DERIVED_A, "a", DERIVED_B, "b"));
    }

    public static TestContentDerivedFieldsProvider returning(Map<String, Object> fields)
    {
        return new TestContentDerivedFieldsProvider(fields, false);
    }

    public static TestContentDerivedFieldsProvider failing()
    {
        return new TestContentDerivedFieldsProvider(Map.of(), true);
    }

    @Override
    public Set<String> fieldNames()
    {
        return OWNED_FIELD_NAMES;
    }

    @Override
    public Map<String, Object> fieldsFor(String contentText)
    {
        if (failing)
        {
            throw new IllegalStateException("boom");
        }
        return fields;
    }
}
