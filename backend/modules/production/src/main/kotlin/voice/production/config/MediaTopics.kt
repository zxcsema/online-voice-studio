package voice.production.config

import org.apache.kafka.clients.admin.NewTopic
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.util.backoff.FixedBackOff
import voice.contracts.production.MEDIA_COMMANDS
import voice.contracts.production.MEDIA_EVENTS

private const val MEDIA_TOPIC_PARTITIONS = 1
private const val MEDIA_TOPIC_REPLICAS = 1
private const val KAFKA_RETRY_DELAY_MS = 1_000L

@Configuration
@EnableScheduling
class MediaTopics {
    @Bean
    fun mediaCommands(): NewTopic = topic(MEDIA_COMMANDS)

    @Bean
    fun mediaEvents(): NewTopic = topic(MEDIA_EVENTS)

    @Bean
    fun kafkaErrorHandler() = DefaultErrorHandler(FixedBackOff(KAFKA_RETRY_DELAY_MS, FixedBackOff.UNLIMITED_ATTEMPTS))

    private fun topic(name: String): NewTopic =
        TopicBuilder.name(name).partitions(MEDIA_TOPIC_PARTITIONS).replicas(MEDIA_TOPIC_REPLICAS).build()
}
