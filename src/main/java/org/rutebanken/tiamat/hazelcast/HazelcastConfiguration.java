/*
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved by
 * the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *   https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */

package org.rutebanken.tiamat.hazelcast;

import com.hazelcast.config.Config;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.config.NetworkConfig;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.hibernate.CacheEnvironment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HazelcastConfiguration {

    /**
     * Starts the Hazelcast instance of the hibernate second level cache from a programmatic config,
     * and makes the region factory reuse it by name.
     * Without it, the region factory loads hazelcast.xml, and Hazelcast validates it with the Xerces SchemaFactory,
     * which does not support the XXE protection properties.
     */
    @Bean
    public HibernatePropertiesCustomizer secondLevelCacheHazelcastInstanceCustomizer(
            @Value("${hazelcast.instance.name:hz-tiamat}") String instanceName,
            @Value("${hazelcast.second-level-cache.cluster.name:tiamat}") String clusterName,
            @Value("${hazelcast.second-level-cache.port:5705}") int port) {
        return properties -> {
            Config config = new Config()
                    .setInstanceName(instanceName)
                    .setClusterName(clusterName);
            NetworkConfig networkConfig = config.getNetworkConfig().setPort(port).setPortAutoIncrement(true);
            JoinConfig joinConfig = networkConfig.getJoin();
            joinConfig.getAutoDetectionConfig().setEnabled(false);
            joinConfig.getMulticastConfig().setEnabled(false);
            joinConfig.getTcpIpConfig().setEnabled(false);
            Hazelcast.newHazelcastInstance(config);

            properties.put(CacheEnvironment.HAZELCAST_INSTANCE_NAME, instanceName);
            properties.put(CacheEnvironment.SHUTDOWN_ON_STOP, "true");
        };
    }

    /**
     * Hazelcast is set up before spring context beacuse of using second level cache with hazelcast.
     * To be able to use hazelcast instance in other parts of the application, expose it as spring bean here.
     */
    @Bean
    public HazelcastInstance getHazelcastInstanceFromTiamatHazelcastCacheRegionFactory(@Autowired ExtendedHazelcastService hazelcastService) {
        return hazelcastService.getHazelcastInstance();
    }

}
