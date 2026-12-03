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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.alfresco.indexing.shared.TestContentDerivedFieldsProvider.DERIVED_A;
import static org.alfresco.indexing.shared.TestContentDerivedFieldsProvider.DERIVED_B;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.alfresco.indexing.shared.TestContentDerivedFieldsProvider;
import org.alfresco.indexing.shared.TransformStatus;
import org.alfresco.indexing.shared.opensearch.command.ContentClearCmd;
import org.alfresco.indexing.shared.opensearch.command.ContentIndexCmd;

class ContentFieldsTest
{
    private static final String NODE_ID = "node";
    private static final long TIMESTAMP = 1000L;
    private static final String TEXT = "extracted text";
    private static final String CONTENT = "cm%3Acontent";
    private static final String TR_STATUS = "cm%3Acontent%2Etr_status";
    private static final String TR_EX = "cm%3Acontent%2Etr_ex";
    private static final String CONTENT_TIMESTAMP = "CONTENT_INDEXING_LAST_UPDATE";

    private static final ContentIndexCmd TEXT_INDEXED = ContentIndexCmd.withTextScript(NODE_ID, TIMESTAMP, TEXT);
    private static final ContentIndexCmd TRANSFORM_FAILED = ContentIndexCmd.withExceptionScript(NODE_ID, TIMESTAMP, TransformStatus.TRANSFORM_FAILED, "error");
    private static final ContentClearCmd EXCLUDED = new ContentClearCmd(NODE_ID, TIMESTAMP, TIMESTAMP);

    @Nested
    @DisplayName("with a derived fields provider")
    class WithProvider
    {
        @Test
        @DisplayName("indexed text writes the text and its derived fields, and drops a previous transform failure")
        void textIndexed()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.returningBoth());

            var assigned = contentFields.toAssign(TEXT_INDEXED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP, CONTENT, TEXT, DERIVED_A, "a", DERIVED_B, "b"));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(TR_STATUS, TR_EX);
        }

        @Test
        @DisplayName("indexed text removes the derived fields the provider returns no value for")
        void derivedFieldNoLongerReturned()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.returning(Map.of(DERIVED_A, "a")));

            var assigned = contentFields.toAssign(TEXT_INDEXED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP, CONTENT, TEXT, DERIVED_A, "a"));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(TR_STATUS, TR_EX, DERIVED_B);
        }

        @Test
        @DisplayName("a failing provider still lets the text be indexed, and all derived fields are removed")
        void providerFails()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.failing());

            var assigned = contentFields.toAssign(TEXT_INDEXED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP, CONTENT, TEXT));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(TR_STATUS, TR_EX, DERIVED_A, DERIVED_B);
        }

        @Test
        @DisplayName("a transform failure records the failure and removes the text with its derived fields")
        void transformFailed()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.returningBoth());

            var assigned = contentFields.toAssign(TRANSFORM_FAILED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP, TR_STATUS, TransformStatus.TRANSFORM_FAILED.name(), TR_EX, "error"));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(CONTENT, DERIVED_A, DERIVED_B);
        }

        @Test
        @DisplayName("excluding the content stores only the timestamp and removes every content field")
        void contentExcluded()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.returningBoth());

            var assigned = contentFields.toAssign(EXCLUDED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(CONTENT, TR_STATUS, TR_EX, DERIVED_A, DERIVED_B);
        }

        @Test
        @DisplayName("the derived field names are the ones the provider owns")
        void derivedFieldNames()
        {
            var contentFields = new ContentFields(TestContentDerivedFieldsProvider.returningBoth());

            assertThat(contentFields.derivedFieldNames()).containsExactlyInAnyOrder(DERIVED_A, DERIVED_B);
        }
    }

    @Nested
    @DisplayName("without a derived fields provider (Community)")
    class WithoutProvider
    {
        private final ContentFields contentFields = new ContentFields(ContentDerivedFieldsProvider.NONE);

        @Test
        @DisplayName("indexed text writes only the text and drops a previous transform failure")
        void textIndexed()
        {
            var assigned = contentFields.toAssign(TEXT_INDEXED);

            assertThat(assigned).isEqualTo(Map.of(CONTENT_TIMESTAMP, TIMESTAMP, CONTENT, TEXT));
            assertThat(contentFields.toRemove(assigned)).containsExactlyInAnyOrder(TR_STATUS, TR_EX);
        }

        @Test
        @DisplayName("a transform failure removes only the text")
        void transformFailed()
        {
            assertThat(contentFields.toRemove(contentFields.toAssign(TRANSFORM_FAILED))).containsExactly(CONTENT);
        }

        @Test
        @DisplayName("excluding the content removes the text and the transform status and error")
        void contentExcluded()
        {
            assertThat(contentFields.toRemove(contentFields.toAssign(EXCLUDED))).containsExactlyInAnyOrder(CONTENT, TR_STATUS, TR_EX);
        }

        @Test
        @DisplayName("there are no derived fields")
        void noDerivedFields()
        {
            assertThat(contentFields.derivedFieldNames()).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {CONTENT, TR_STATUS, TR_EX, CONTENT_TIMESTAMP})
    @DisplayName("a provider cannot own the content text, transform or timestamp fields")
    void rejectsProviderOwningReservedField(String fieldName)
    {
        var provider = new ContentDerivedFieldsProvider() {
            @Override
            public Set<String> fieldNames()
            {
                return Set.of(DERIVED_A, fieldName);
            }

            @Override
            public Map<String, Object> fieldsFor(String contentText)
            {
                return Map.of();
            }
        };

        assertThatThrownBy(() -> new ContentFields(provider))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(fieldName);
    }
}
