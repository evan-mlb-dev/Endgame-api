package com.endgame.endgameapi.dto;

import com.endgame.endgameapi.model.Show;

import java.util.List;

public record ShowPageDto(List<Show> content, int page, boolean hasNext, long total) {
}
