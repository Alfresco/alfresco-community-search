/*-
 * #%L
 * Alfresco Search Community :: Reindexing Core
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
package org.alfresco.reindexing.processors;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import org.alfresco.indexing.shared.config.FilteringConfig;
import org.alfresco.reindexing.model.ReindexingEvent;
import org.alfresco.repo.event.v1.model.EventData;
import org.alfresco.repo.event.v1.model.EventType;
import org.alfresco.repo.event.v1.model.NodeResource;
import org.alfresco.repo.event.v1.model.RepoEvent;

class ReindexEventNodeAspectFilterProcessorTest
{

    @Test
    void should_filterNotAllowedAspects() throws Exception
    {
        FilteringConfig config = new FilteringConfig();
        config.setNodeAspects(List.of("notAllowed"));

        ReindexEventNodeAspectFilterProcessor processor = new ReindexEventNodeAspectFilterProcessor(config);

        // given
        ReindexingEvent reindexingEvent = eventWithAspects(Set.of("notAllowed"));

        // when
        ReindexingEvent processed = processor.process(reindexingEvent);

        // then
        assertThat(processed).isNull();
    }

    @Test
    void should_notFilterAllowedAspects() throws Exception
    {
        FilteringConfig config = new FilteringConfig();
        config.setNodeAspects(List.of("notAllowed"));

        ReindexEventNodeAspectFilterProcessor processor = new ReindexEventNodeAspectFilterProcessor(config);

        // given
        ReindexingEvent reindexingEvent = eventWithAspects(Set.of("allowed"));

        // when
        ReindexingEvent processed = processor.process(reindexingEvent);

        // then
        assertThat(processed).isNotNull();
    }

    @Test
    void should_stripConfiguredAspects() throws Exception
    {
        FilteringConfig config = new FilteringConfig();
        config.setNodeAspects(List.of("sys:hidden"));
        config.setStrippedAspects(List.of("sys:archived", "sys:undeletable", "cm:titled"));

        ReindexEventNodeAspectFilterProcessor processor = new ReindexEventNodeAspectFilterProcessor(config);

        // given
        ReindexingEvent reindexingEvent = eventWithAspects(Set.of("cm:titled", "cm:auditable", "sys:archived", "sys:undeletable"));

        // when
        ReindexingEvent processed = processor.process(reindexingEvent);

        // then
        assertThat(processed.getData().getResource().getAspectNames()).containsExactly("cm:auditable");
    }

    @Test
    void should_keepAllAspects_when_noStrippedAspectsConfigured() throws Exception
    {
        FilteringConfig config = new FilteringConfig();
        config.setNodeAspects(List.of("sys:hidden"));

        ReindexEventNodeAspectFilterProcessor processor = new ReindexEventNodeAspectFilterProcessor(config);

        // given
        ReindexingEvent reindexingEvent = eventWithAspects(Set.of("cm:titled", "sys:archived"));

        // when
        ReindexingEvent processed = processor.process(reindexingEvent);

        // then
        assertThat(processed).isSameAs(reindexingEvent);
    }

    private static ReindexingEvent eventWithAspects(Set<String> aspects)
    {
        NodeResource resource = NodeResource.builder().setNodeType("nodeType").setAspectNames(aspects).build();
        return ReindexingEvent.builder()
                .withRepoEvent(RepoEvent.<EventData<NodeResource>> builder()
                        .setType(EventType.NODE_CREATED.getType())
                        .setData(EventData.<NodeResource> builder().setResource(resource).build())
                        .build())
                .build();
    }
}
