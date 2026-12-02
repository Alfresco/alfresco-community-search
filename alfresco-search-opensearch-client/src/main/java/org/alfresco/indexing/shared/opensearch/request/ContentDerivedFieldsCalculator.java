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
import java.util.Objects;
import java.util.Set;

import lombok.extern.slf4j.Slf4j;

/**
 * Applies the {@link ContentDerivedFieldsProvider} contract and calculates the derived fields for a content text.
 */
@Slf4j
final class ContentDerivedFieldsCalculator
{
    private final ContentDerivedFieldsProvider provider;
    private final Set<String> fieldNames;

    ContentDerivedFieldsCalculator(ContentDerivedFieldsProvider provider)
    {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.fieldNames = Set.copyOf(provider.fieldNames());
    }

    Set<String> fieldNames()
    {
        return fieldNames;
    }

    Map<String, Object> calculate(String nodeId, String contentText)
    {
        Map<String, Object> values;
        try
        {
            values = provider.fieldsFor(contentText);
        }
        catch (RuntimeException e)
        {
            log.warn("{} failed for node {}; the content is indexed without {}", providerName(), nodeId, fieldNames, e);
            return Map.of();
        }
        if (!isValid(values))
        {
            log.warn("{} returned {} for node {}, but may return only {}, each with a non-null value; the content is indexed without them",
                    providerName(), values == null ? null : values.keySet(), nodeId, fieldNames);
            return Map.of();
        }
        return Map.copyOf(values);
    }

    private boolean isValid(Map<String, Object> values)
    {
        return values != null && values.entrySet().stream()
                .allMatch(field -> field.getKey() != null && field.getValue() != null && fieldNames.contains(field.getKey()));
    }

    private String providerName()
    {
        return provider.getClass().getName();
    }
}
