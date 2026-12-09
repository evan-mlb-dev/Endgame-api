package com.endgame.endgameapi.model;

import com.endgame.endgameapi.repository.GameNames;
import com.endgame.endgameapi.controller.RawgController;
import com.endgame.endgameapi.dto.GameDTO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "games", indexes = {
        @Index(name = "idx_games_rating", columnList = "rating"),
        @Index(name = "idx_games_released", columnList = "released"),
        @Index(name = "idx_games_name_key", columnList = "nameKey"),
        @Index(name = "idx_games_popularity", columnList = "popularity")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Game {
    private static final Logger logger = LoggerFactory.getLogger(RawgController.class);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private Long rawgId;

    @Column(unique = true)
    private Long igdbId;

    @Column(nullable = false)
    private String name;

    private String backgroundImage;

    private Double rating;

    private Integer popularity;


    @ElementCollection
    @CollectionTable(name = "game_genres", joinColumns = @JoinColumn(name = "game_id"), indexes = {
            @Index(name = "idx_game_genres_game_id", columnList = "game_id"),
            @Index(name = "idx_game_genres_genre", columnList = "genre, game_id")
    })
    @Column(name = "genre")
    @Builder.Default
    private List<String> genres = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "game_tags", joinColumns = @JoinColumn(name = "game_id"), indexes = {
            @Index(name = "idx_game_tags_game_id", columnList = "game_id"),
            @Index(name = "idx_game_tags_tag", columnList = "tag, game_id")
    })
    @Column(name = "tag")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    private int playtime;

    private String released;

    @JsonIgnore
    @Builder.Default
    @Column(columnDefinition = "boolean default false not null")
    private boolean adult = false;

    @JsonIgnore
    @Builder.Default
    @Column(columnDefinition = "boolean default false not null")
    private boolean banned = false;

    private Integer timeToBeatMain;

    private Integer timeToBeatCompletionist;

    @JsonIgnore
    private LocalDateTime timeToBeatCheckedAt;

    @JsonIgnore
    private String nameKey;

    private LocalDateTime createdAt;

    public Game(GameDTO dto) {
        this.rawgId = dto.getRawgId();
        this.name = dto.getName();
        this.backgroundImage = dto.getBackgroundImage();
        this.rating = dto.getRating();
        this.popularity = dto.getAdded();
        this.playtime = dto.getPlaytime();
        this.released = dto.getReleased();
        this.genres = new ArrayList<>(dto.getGenres());
        this.tags = new ArrayList<>(dto.getTags());
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        nameKey = GameNames.key(name);
    }

    @PreUpdate
    protected void onUpdate() {
        nameKey = GameNames.key(name);
    }
}