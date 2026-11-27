package cd.docteurx.web.dto;

import cd.docteurx.domain.JournalAudit;

import java.time.Instant;

public final class AuditDtos {
    private AuditDtos() { }

    public record EntreeAuditDto(Long id, Instant quand, Long acteurId, String acteur, String role,
                                 String action, String cibleType, Long cibleId, String detail, String ip) {
        public static EntreeAuditDto de(JournalAudit j) {
            return new EntreeAuditDto(j.getId(), j.getQuand(), j.getActeurId(), j.getActeurNom(), j.getActeurRole(),
                    j.getAction(), j.getCibleType(), j.getCibleId(), j.getDetail(), j.getIp());
        }
    }
}
