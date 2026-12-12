package voice.worker

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.util.backoff.FixedBackOff
import voice.media.config.ObjectStorageConfiguration
import voice.worker.messaging.KAFKA_RETRY_DELAY_MS

@SpringBootApplication
@Import(ObjectStorageConfiguration::class)
class WorkerApplication {
    @Bean
    fun kafkaErrorHandler() = DefaultErrorHandler(FixedBackOff(KAFKA_RETRY_DELAY_MS, FixedBackOff.UNLIMITED_ATTEMPTS))
}

fun main(args: Array<String>) {
    runApplication<WorkerApplication>(*args)
}
