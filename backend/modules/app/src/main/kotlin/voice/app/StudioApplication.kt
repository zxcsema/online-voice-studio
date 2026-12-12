package voice.app

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.runApplication
import org.springframework.data.jpa.repository.config.EnableJpaRepositories

@SpringBootApplication(scanBasePackages = ["voice"])
@EntityScan("voice")
@EnableJpaRepositories("voice")
class StudioApplication

fun main(args: Array<String>) {
    runApplication<StudioApplication>(*args)
}
