package tz.co.chambaka.glyt.domain.enums;

import org.junit.jupiter.api.Test;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.InteractionChannel;

import static org.assertj.core.api.Assertions.assertThat;

class InteractionChannelTest {

    @Test
    void valuesAreStable() {
        assertThat(InteractionChannel.values())
                .containsExactly(
                        InteractionChannel.CALL,
                        InteractionChannel.WHATSAPP,
                        InteractionChannel.EMAIL,
                        InteractionChannel.OTHER
                );
        assertThat(InteractionChannel.valueOf("CALL")).isEqualTo(InteractionChannel.CALL);
        assertThat(InteractionChannel.EMAIL.name()).isEqualTo("EMAIL");
    }
}
