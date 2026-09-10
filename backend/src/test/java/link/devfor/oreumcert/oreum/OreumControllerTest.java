package link.devfor.oreumcert.oreum;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class OreumControllerTest {
    @Test
    void doesNotExposeHiddenOrRetiredOreumDetailsToThePublic() {
        var oreums = mock(OreumRepository.class);
        var oreumId = UUID.randomUUID();
        when(oreums.findByIdAndStatus(oreumId, OreumStatus.ACTIVE)).thenReturn(Optional.empty());
        var controller = new OreumController(oreums, mock(VerificationPointRepository.class));

        assertThatThrownBy(() -> controller.detail(oreumId))
                .isInstanceOf(ResponseStatusException.class);
    }
}
