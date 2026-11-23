package com.endgame.endgameapi.dto;

import java.util.List;

public record GameFiltersDto(List<FacetDto> genres, List<FacetDto> tags) {
}
