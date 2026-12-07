package tz.co.chambaka.glyt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(exclude = MailSenderAutoConfiguration.class)
@ConfigurationPropertiesScan
public class GlytApplication {

    public static void main(String[] args) {
        // Label artwork / QR compositing must work without a display (Docker, CI).
        System.setProperty("java.awt.headless", "true");
        SpringApplication.run(GlytApplication.class, args);
    }
}
