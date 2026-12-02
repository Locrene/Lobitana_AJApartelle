package edu.cit.lobitana.ajapartelle.room.dto;

import edu.cit.lobitana.ajapartelle.room.entity.RoomType;

import java.math.BigDecimal;

public record RoomTypeResponse(Long id, String name, String description, int capacity, BigDecimal nightlyRate) {
    public static RoomTypeResponse from(RoomType t) {
        return new RoomTypeResponse(t.getId(), t.getName(), t.getDescription(), t.getCapacity(), t.getNightlyRate());
    }
}
