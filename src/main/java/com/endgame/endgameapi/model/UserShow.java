package com.endgame.endgameapi.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "user_shows",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "show_id"}),
        indexes = @Index(name = "idx_user_shows_user_type", columnList = "user_id, type")
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserShow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @JsonProperty("gameId")
    @Column(nullable = false)
    private Long showId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShowType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 30)
    private GameStatus status;

    @Column(nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private Integer progress = 0;

    @Column(nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private Integer position = 0;

    private LocalDate completedAt;

    private LocalDate statusChangedAt;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
