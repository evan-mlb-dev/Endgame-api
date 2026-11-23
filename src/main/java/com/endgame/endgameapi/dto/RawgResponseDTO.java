package com.endgame.endgameapi.dto;

import java.util.List;

public class RawgResponseDTO {
    private List<GameDTO> results;
    private String next;

    public List<GameDTO> getResults() { return results; }
    public void setResults(List<GameDTO> results) { this.results = results; }

    public String getNext() { return next; }
    public void setNext(String next) { this.next = next; }
}