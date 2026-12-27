package com.clubee.server.modules.term.entity;

import com.clubee.server.common.entity.BaseEntity;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.api.HandoverItemKind;
import com.clubee.server.modules.term.api.HandoverPayload;
import com.clubee.server.modules.term.api.HandoverSource;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "term_handover_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HandoverItem extends BaseEntity {
    @Column(name = "club_id", nullable = false, updatable = false)
    private UUID clubId;
    @Column(name = "handover_id", nullable = false, updatable = false)
    private UUID handoverId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private HandoverItemKind kind;
    @Column(name = "ref_id", nullable = false, updatable = false)
    private UUID refId;
    @Column(nullable = false)
    private String status;
    @Column(nullable = false, length = 300)
    private String title;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private HandoverPayload payload;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_revisions", nullable = false, columnDefinition = "jsonb")
    private List<HandoverSource.Revision> sourceRevisions;
    @Column(name = "sort_key", nullable = false, columnDefinition = "text")
    private String sortKey;
    @Column(columnDefinition = "text")
    private String note;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Confirmation confirmation;
    @Column(name = "confirmation_revision", nullable = false)
    private long confirmationRevision;

    public record LeadDecision(String action, PersonName person) {
    }

    public record Confirmation(PersonName by, Instant at, LeadDecision eventLead, String reason) {
    }

    public void confirm(PersonName actor, Instant at, LeadDecision decision, String reason) {
        if ("RESOLVED".equals(status)) throw new IllegalStateException("Item has no handover obligation");
        status = "CONFIRMED";
        note = null;
        confirmation = new Confirmation(actor, at, decision, reason);
        confirmationRevision++;
    }

    public void invalidateConfirmation() {
        status = "PENDING";
        confirmation = null;
        note = "Người được chọn làm Trưởng BTC không còn đủ điều kiện. Hãy xác nhận lại.";
    }

    public static HandoverItem pending(Handover handover, HandoverSource source) {
        var item = new HandoverItem();
        item.clubId = handover.getClubId();
        item.handoverId = handover.getId();
        item.kind = source.kind();
        item.refId = source.refId();
        item.status = "PENDING";
        item.title = source.title();
        item.payload = source.payload();
        item.sourceRevisions = source.revisions();
        item.sortKey = source.sortKey();
        return item;
    }

    public boolean refresh(HandoverSource source) {
        if (source == null) {
            if ("RESOLVED".equals(status)) return false;
            status = "RESOLVED";
            confirmation = null;
            note = "Đối tượng đã hết nghĩa vụ bàn giao nên không cần bàn giao nữa.";
            return true;
        }
        if ("RESOLVED".equals(status)) {
            status = "PENDING";
            note = "Mục này cần bàn giao trở lại.";
        } else if (Objects.equals(title, source.title()) && Objects.equals(payload, source.payload())
            && Objects.equals(sourceRevisions, source.revisions()) && Objects.equals(sortKey, source.sortKey())) return false;
        else note = "Dữ liệu nguồn đã thay đổi. Hãy xem lại thông tin mới nhất.";
        status = "PENDING";
        confirmation = null;
        title = source.title();
        payload = source.payload();
        sourceRevisions = source.revisions();
        sortKey = source.sortKey();
        return true;
    }
}
