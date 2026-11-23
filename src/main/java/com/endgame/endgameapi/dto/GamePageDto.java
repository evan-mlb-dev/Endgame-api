package com.endgame.endgameapi.dto;

import com.endgame.endgameapi.model.Game;

import java.util.List;

public record GamePageDto(List<Game> content, int page, boolean hasNext, long total) {
}
