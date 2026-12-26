package com.safepathjdbc.model;

import java.time.LocalDateTime;

public class TripSession {
    private String tripId;
    private String shareToken;
    private Integer userId;
    private Double originLat;
    private Double originLon;
    private Double destLat;
    private Double destLon;
    private Double lastLat;
    private Double lastLon;
    private String contactLabel;
    private LocalDateTime expectedArrivalAt;
    private String status;
    private LocalDateTime sosTriggeredAt;
    private String sosNote;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public String getTripId() { return tripId; }
    public void setTripId(String tripId) { this.tripId = tripId; }
    public String getShareToken() { return shareToken; }
    public void setShareToken(String shareToken) { this.shareToken = shareToken; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public Double getOriginLat() { return originLat; }
    public void setOriginLat(Double originLat) { this.originLat = originLat; }
    public Double getOriginLon() { return originLon; }
    public void setOriginLon(Double originLon) { this.originLon = originLon; }
    public Double getDestLat() { return destLat; }
    public void setDestLat(Double destLat) { this.destLat = destLat; }
    public Double getDestLon() { return destLon; }
    public void setDestLon(Double destLon) { this.destLon = destLon; }
    public Double getLastLat() { return lastLat; }
    public void setLastLat(Double lastLat) { this.lastLat = lastLat; }
    public Double getLastLon() { return lastLon; }
    public void setLastLon(Double lastLon) { this.lastLon = lastLon; }
    public String getContactLabel() { return contactLabel; }
    public void setContactLabel(String contactLabel) { this.contactLabel = contactLabel; }
    public LocalDateTime getExpectedArrivalAt() { return expectedArrivalAt; }
    public void setExpectedArrivalAt(LocalDateTime expectedArrivalAt) { this.expectedArrivalAt = expectedArrivalAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getSosTriggeredAt() { return sosTriggeredAt; }
    public void setSosTriggeredAt(LocalDateTime sosTriggeredAt) { this.sosTriggeredAt = sosTriggeredAt; }
    public String getSosNote() { return sosNote; }
    public void setSosNote(String sosNote) { this.sosNote = sosNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
