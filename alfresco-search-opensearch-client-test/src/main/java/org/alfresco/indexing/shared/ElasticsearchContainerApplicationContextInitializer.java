/*-
 * #%L
 * Alfresco Search Community :: OpenSearch Client :: Test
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

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.utility.DockerImageName;

public class ElasticsearchContainerApplicationContextInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext>
{

    public static final String ELASTICSEARCH_VERSION = loadElasticsearchVersion();

    public static ElasticsearchContainer elasticsearchContainer = new ElasticsearchContainer(
            DockerImageName.parse("docker.elastic.co/elasticsearch/elasticsearch:" + ELASTICSEARCH_VERSION)
                    .asCompatibleSubstituteFor("docker.elastic.co/elasticsearch/elasticsearch"))
                            .withEnv("xpack.security.enabled", "false")
                            .withEnv("ES_JAVA_OPTS", "-Xms2g -Xmx2g")
                            .withReuse(true);

    private static String loadElasticsearchVersion()
    {
        String version = System.getProperty("dist.elasticsearch.version");
        if (version == null || version.isBlank())
        {
            throw new IllegalStateException(
                    "System property 'dist.elasticsearch.version' must be set (configured for surefire/failsafe in the root pom)");
        }
        return version;
    }

    public static String getHttpHostAddressProperty()
    {
        return "spring.elasticsearch.uris=http://" + elasticsearchContainer.getHttpHostAddress();
    }

    @Override
    public void initialize(ConfigurableApplicationContext context)
    {
        if (!elasticsearchContainer.isRunning())
        {
            elasticsearchContainer.start();
        }

        TestPropertyValues.of(getHttpHostAddressProperty())
                .applyTo(context);
    }
}
