package com.endgame.endgameapi.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shows", indexes = {
        @Index(name = "idx_shows_type_rating", columnList = "type, rating"),
        @Index(name = "idx_shows_type_released", columnList = "type, released"),
        @Index(name = "idx_shows_type_popularity", columnList = "type, popularity")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Show {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShowType type;

    @Column(unique = true)
    private Long anilistId;

    @Column(unique = true)
    private Long tmdbId;

    @Column(nullable = false)
    private String name;

    private String altName;

    private String backgroundImage;

    private String coverImage;

    private Double rating;

    private Integer popularity;

    private String released;

    private Integer episodes;

    private Integer episodeDuration;

    private String format;

    @JsonIgnore
    private Long prequelAnilistId;

    @JsonIgnore
    private Long groupRootId;

    @JsonIgnore
    private Integer groupEpisodes;

    @JsonIgnore
    private Integer groupRuntimeMinutes;

    private Integer seasons;

    @ElementCollection
    @CollectionTable(name = "show_genres", joinColumns = @JoinColumn(name = "show_id"), indexes = {
            @Index(name = "idx_show_genres_show_id", columnList = "show_id"),
            @Index(name = "idx_show_genres_genre", columnList = "genre, show_id")
    })
    @Column(name = "genre")
    @Builder.Default
    private List<String> genres = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "show_tags", joinColumns = @JoinColumn(name = "show_id"), indexes = {
            @Index(name = "idx_show_tags_show_id", columnList = "show_id"),
            @Index(name = "idx_show_tags_tag", columnList = "tag, show_id")
    })
    @Column(name = "tag")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @JsonIgnore
    @Builder.Default
    @Column(columnDefinition = "boolean default false not null")
    private boolean adult = false;

    @JsonIgnore
    @Builder.Default
    @Column(columnDefinition = "boolean default false not null")
    private boolean banned = false;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @JsonProperty("playtime")
    public Integer getPlaytime() {
        Integer seconds = getRuntimeSeconds();
        return seconds == null ? null : Math.round(seconds / 3600f);
    }

    public Integer getEpisodes() {
        return groupEpisodes != null && groupEpisodes > 0 ? groupEpisodes : episodes;
    }

    @JsonIgnore
    public Integer getRuntimeSeconds() {
        if (groupRuntimeMinutes != null && groupRuntimeMinutes > 0) {
            return groupRuntimeMinutes * 60;
        }
        if (episodes == null || episodeDuration == null || episodes <= 0 || episodeDuration <= 0) {
            return null;
        }
        return episodes * episodeDuration * 60;
    }
}
