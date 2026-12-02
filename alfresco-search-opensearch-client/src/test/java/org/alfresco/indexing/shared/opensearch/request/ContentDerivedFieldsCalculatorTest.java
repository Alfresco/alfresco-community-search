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

import static org.alfresco.indexing.shared.TestContentDerivedFieldsProvider.DERIVED_A;
import static org.alfresco.indexing.shared.TestContentDerivedFieldsProvider.DERIVED_B;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import org.alfresco.indexing.shared.TestContentDerivedFieldsProvider;

class ContentDerivedFieldsCalculatorTest
{
    private static final String NODE_ID = "node-1";
    private static final String TEXT = "some text";

    private final Logger logger = (Logger) LoggerFactory.getLogger(ContentDerivedFieldsCalculator.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void attachAppender()
    {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachAppender()
    {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    @DisplayName("all owned fields with values are accepted")
    void shouldAcceptAllOwnedFields()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returningBoth());

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEqualTo(Map.of(DERIVED_A, "a", DERIVED_B, "b"));
        assertThat(warnings()).isEmpty();
    }

    @Test
    @DisplayName("a subset of the owned fields is accepted")
    void shouldAcceptSubsetOfOwnedFields()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(Map.of(DERIVED_A, "a")));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEqualTo(Map.of(DERIVED_A, "a"));
        assertThat(warnings()).isEmpty();
    }

    @Test
    @DisplayName("an empty result means no fields and is not logged")
    void shouldAcceptEmptyResult()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(Map.of()));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(warnings()).isEmpty();
    }

    @Test
    @DisplayName("a result with a field the provider does not own is rejected as a whole and logged")
    void shouldRejectResultWithNotOwnedField()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(Map.of(DERIVED_A, "a", "NOT_OWNED", "x")));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(warnings()).singleElement().asString().contains("NOT_OWNED", NODE_ID);
    }

    @Test
    @DisplayName("a result with a null value is rejected as a whole and logged")
    void shouldRejectResultWithNullValue()
    {
        var values = new HashMap<String, Object>();
        values.put(DERIVED_A, "a");
        values.put(DERIVED_B, null);
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(values));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(warnings()).singleElement().asString().contains(NODE_ID);
    }

    @Test
    @DisplayName("a result with a null field name is rejected as a whole and logged")
    void shouldRejectResultWithNullFieldName()
    {
        var values = new HashMap<String, Object>();
        values.put(null, "x");
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(values));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(warnings()).hasSize(1);
    }

    @Test
    @DisplayName("a null result is treated as no fields and logged")
    void shouldRejectNullResult()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(null));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(warnings()).singleElement().asString().contains("null", NODE_ID);
    }

    @Test
    @DisplayName("an exception is treated as no fields and logged with its cause")
    void shouldTreatExceptionAsNoFields()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.failing());

        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(NODE_ID);
            assertThat(event.getThrowableProxy().getMessage()).isEqualTo("boom");
        });
    }

    @Test
    @DisplayName("values derived from the content are not logged")
    void shouldNotLogValues()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(Map.of(DERIVED_A, "secret-value", "NOT_OWNED", "x")));

        calculator.calculate(NODE_ID, TEXT);

        assertThat(warnings()).singleElement().asString().doesNotContain("secret-value");
    }

    @Test
    @DisplayName("the owned fields are read once, so a provider cannot change them later")
    void shouldCopyFieldNamesOnce()
    {
        Set<String> mutableFieldNames = new HashSet<>(Set.of(DERIVED_A));
        var provider = new ContentDerivedFieldsProvider() {
            @Override
            public Set<String> fieldNames()
            {
                return mutableFieldNames;
            }

            @Override
            public Map<String, Object> fieldsFor(String contentText)
            {
                return Map.of(DERIVED_B, "b");
            }
        };
        var calculator = new ContentDerivedFieldsCalculator(provider);

        mutableFieldNames.add(DERIVED_B);

        assertThat(calculator.fieldNames()).containsExactly(DERIVED_A);
        assertThat(calculator.calculate(NODE_ID, TEXT)).isEmpty();
    }

    @Test
    @DisplayName("the accepted result cannot be modified")
    void shouldReturnUnmodifiableResult()
    {
        var calculator = new ContentDerivedFieldsCalculator(TestContentDerivedFieldsProvider.returning(new HashMap<>(Map.of(DERIVED_A, "a"))));

        assertThat(calculator.calculate(NODE_ID, TEXT)).isUnmodifiable();
    }

    private List<String> warnings()
    {
        return appender.list.stream()
                .filter(event -> event.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }
}
