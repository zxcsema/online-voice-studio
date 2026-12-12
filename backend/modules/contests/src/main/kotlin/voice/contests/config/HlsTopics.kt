package voice.contests.config

import org.apache.kafka.clients.admin.NewTopic
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import voice.contracts.contests.HLS_COMMANDS
import voice.contracts.contests.HLS_EVENTS

@Configuration(proxyBeanMethods = false)
internal class HlsTopics {
    @Bean
    fun hlsCommands(): NewTopic = TopicBuilder.name(HLS_COMMANDS).partitions(1).replicas(1).build()

    @Bean
    fun hlsEvents(): NewTopic = TopicBuilder.name(HLS_EVENTS).partitions(1).replicas(1).build()
}
