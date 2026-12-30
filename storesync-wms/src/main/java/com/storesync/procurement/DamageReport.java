package com.storesync.procurement;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "damage_reports")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DamageReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grn_line_id", nullable = false)
    private Long grnLineId;

    @Column(nullable = false)
    private int quantity;

    @Column(length = 50)
    private String reason;

    @Column(length = 255)
    private String description;

    @Column(name = "photo_url", length = 255)
    private String photoUrl;

    @Column(name = "reported_by")
    private Long reportedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public DamageReport(Long grnLineId, int quantity, String reason, String description, String photoUrl, Long reportedBy) {
        this.grnLineId = grnLineId;
        this.quantity = quantity;
        this.reason = reason;
        this.description = description;
        this.photoUrl = photoUrl;
        this.reportedBy = reportedBy;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now();
        }
    }
}
