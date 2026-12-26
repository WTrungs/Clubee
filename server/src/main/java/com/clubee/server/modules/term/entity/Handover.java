package com.clubee.server.modules.term.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "term_handover")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Handover extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "from_term_id", nullable = false, updatable = false)
    private UUID fromTermId;
    @Column(name = "to_term_id", nullable = false, updatable = false)
    private UUID toTermId;
    @Column(nullable = false)
    private String status;
    @Column(name = "started_by", nullable = false, updatable = false)
    private UUID startedBy;
    @Column(name = "actor_name", nullable = false, updatable = false)
    private String actorName;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<ElectedAppointment> appointments = List.of();
    @Column(nullable = false)
    private long revision;

    public static Handover start(UUID clubId, UUID from, UUID to, PersonName actor) {
        var result = new Handover();
        result.clubId = clubId;
        result.fromTermId = from;
        result.toTermId = to;
        result.startedBy = actor.id();
        result.actorName = actor.fullName();
        result.status = "OPEN";
        return result;
    }

    public void replaceAppointments(List<ElectedAppointment> appointments) {
        if (!"OPEN".equals(status)) throw new IllegalStateException("Handover is closed");
        this.appointments = List.copyOf(appointments);
        revision++;
    }

    public void refreshCatalogue() {
        revision++;
    }
}
