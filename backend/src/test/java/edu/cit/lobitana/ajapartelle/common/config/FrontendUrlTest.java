package edu.cit.lobitana.ajapartelle.common.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** APP_FRONTEND_URL, the base of password reset links (FR-074, ISS-03), checked once at startup. */
@ExtendWith(OutputCaptureExtension.class)
class FrontendUrlTest {

    private static int warnings(CapturedOutput output) {
        return output.getAll().split(FrontendUrl.LOCAL_ONLY_WARNING, -1).length - 1;
    }

    @Test
    void aLanAddressIsUsedAsItIsWithoutAWarning(CapturedOutput output) {
        FrontendUrl url = new FrontendUrl("http://192.168.1.10:5173");
        assertThat(url.base()).isEqualTo("http://192.168.1.10:5173");
        assertThat(url.isLocalOnly()).isFalse();
        assertThat(warnings(output)).isZero();
    }

    @Test
    void trailingSlashesAndSpacesAreRemoved() {
        assertThat(new FrontendUrl(" https://apartelle.example/app/// ").base()).isEqualTo("https://apartelle.example/app");
        assertThat(new FrontendUrl("HTTP://192.168.1.10:5173/").base()).isEqualTo("HTTP://192.168.1.10:5173");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "http://127.0.0.1:5173/", "http://[::1]:5173", "http://0.0.0.0:5173",
            "http://app.localhost:5173"})
    void anAddressOfThisComputerGivesOneWarning(String value, CapturedOutput output) {
        FrontendUrl url = new FrontendUrl(value);
        assertThat(url.isLocalOnly()).isTrue();
        assertThat(warnings(output)).isEqualTo(1);
        assertThat(output.getAll()).contains("WARN").contains("set APP_FRONTEND_URL to an address that device can reach");
    }

    @Test
    void aMissingValueFallsBackToLocalhostWithOneWarning(CapturedOutput output) {
        FrontendUrl url = new FrontendUrl("  ");
        assertThat(url.base()).isEqualTo(FrontendUrl.DEFAULT);
        assertThat(url.isLocalOnly()).isTrue();
        assertThat(warnings(output)).isEqualTo(1);
        assertThat(output.getAll()).contains("APP_FRONTEND_URL is not set");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://192.168.1.10", "localhost:5173", "192.168.1.10:5173", "http://", "http:// bad host",
            "http://host:5173/?x=1", "http://host:5173/#top", "javascript:alert(1)"})
    void anInvalidValueStopsStartupWithAClearMessage(String value) {
        assertThatThrownBy(() -> new FrontendUrl(value))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_FRONTEND_URL must be an http or https address");
    }

    @Test
    void credentialsInTheValueAreRefusedAndNeverRepeated(CapturedOutput output) {
        assertThatThrownBy(() -> new FrontendUrl("http://admin:s3cret-pass@192.168.1.10:5173"))
                .isInstanceOf(IllegalStateException.class)
                .message().doesNotContain("s3cret-pass").doesNotContain("admin");
        assertThat(output.getAll()).doesNotContain("s3cret-pass");
    }
}
