package com.endgame.endgameapi.dto;

import java.util.List;

public record ReorderRequest(List<Long> gameIds) {
}
