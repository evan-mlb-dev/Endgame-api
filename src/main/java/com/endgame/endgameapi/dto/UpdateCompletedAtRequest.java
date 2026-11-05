package com.endgame.endgameapi.dto;

import java.time.LocalDate;

public record UpdateCompletedAtRequest(LocalDate completedAt) {
}
