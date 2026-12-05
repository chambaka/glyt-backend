package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmailMessageComposerTest {

    private final EmailMessageComposer composer = new EmailMessageComposer(new ObjectMapper());

    @Test
    void passwordResetIncludesCode() {
        var mail = composer.compose("PASSWORD_RESET", "{\"code\":\"A7K3M\",\"name\":\"Ada\"}");
        assertThat(mail.subject()).containsIgnoringCase("password reset");
        assertThat(mail.body()).contains("A7K3M").contains("Ada");
        assertThat(mail.tag()).isEqualTo("GOLYT_PASSWORD_RESET");
    }

    @Test
    void supportTicketUsesTicketId() {
        var mail = composer.compose("SUPPORT_TICKET_CREATED", "{\"ticketId\":42}");
        assertThat(mail.subject()).contains("42");
        assertThat(mail.body()).contains("42");
    }

    @Test
    void unknownTemplateFallsBackSafely() {
        var mail = composer.compose("CUSTOM_THING", "{\"x\":1}");
        assertThat(mail.subject()).contains("CUSTOM_THING");
        assertThat(mail.body()).contains("CUSTOM_THING");
    }
}
