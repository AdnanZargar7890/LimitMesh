package dev.limitmesh.models;

import java.time.Instant;
import java.util.Map;

/**
 * Response model for adaptive rate limiting status
 */
public class AdaptiveStatus {
    
    private String key;
    private CurrentLimits currentLimits;
    private AdaptiveStatusInfo adaptiveStatus;
    private Instant timestamp;
    
    public AdaptiveStatus() {
        this.timestamp = Instant.now();
    }
    
    public AdaptiveStatus(String key, CurrentLimits currentLimits, AdaptiveStatusInfo adaptiveStatus) {
        this.key = key;
        this.currentLimits = currentLimits == null ? null : new CurrentLimits(currentLimits.capacity, currentLimits.refillRate);
        this.adaptiveStatus = adaptiveStatus == null ? null : new AdaptiveStatusInfo(adaptiveStatus.mode, adaptiveStatus.confidence,
            adaptiveStatus.recommendedLimits, adaptiveStatus.reasoning);
        this.timestamp = Instant.now();
    }
    
    // Getters and Setters
    public String getKey() {
        return key;
    }
    
    public void setKey(String key) {
        this.key = key;
    }
    
    public CurrentLimits getCurrentLimits() {
        return currentLimits == null ? null : new CurrentLimits(currentLimits.capacity, currentLimits.refillRate);
    }
    
    public void setCurrentLimits(CurrentLimits currentLimits) {
        this.currentLimits = currentLimits == null ? null : new CurrentLimits(currentLimits.capacity, currentLimits.refillRate);
    }
    
    public AdaptiveStatusInfo getAdaptiveStatus() {
        return adaptiveStatus == null ? null : new AdaptiveStatusInfo(adaptiveStatus.mode, adaptiveStatus.confidence,
            adaptiveStatus.recommendedLimits, adaptiveStatus.reasoning);
    }
    
    public void setAdaptiveStatus(AdaptiveStatusInfo adaptiveStatus) {
        this.adaptiveStatus = adaptiveStatus == null ? null : new AdaptiveStatusInfo(adaptiveStatus.mode, adaptiveStatus.confidence,
            adaptiveStatus.recommendedLimits, adaptiveStatus.reasoning);
    }
    
    public Instant getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }
    
    public static class CurrentLimits {
        private int capacity;
        private int refillRate;
        
        public CurrentLimits() {
            // For JSON deserialization.
        }
        
        public CurrentLimits(int capacity, int refillRate) {
            this.capacity = capacity;
            this.refillRate = refillRate;
        }
        
        public int getCapacity() {
            return capacity;
        }
        
        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }
        
        public int getRefillRate() {
            return refillRate;
        }
        
        public void setRefillRate(int refillRate) {
            this.refillRate = refillRate;
        }
    }
    
    public static class AdaptiveStatusInfo {
        private String mode;
        private double confidence;
        private RecommendedLimits recommendedLimits;
        private Map<String, String> reasoning;
        
        public AdaptiveStatusInfo() {
            // For JSON deserialization.
        }
        
        public AdaptiveStatusInfo(String mode, double confidence, RecommendedLimits recommendedLimits, Map<String, String> reasoning) {
            this.mode = mode;
            this.confidence = confidence;
            this.recommendedLimits = recommendedLimits == null ? null : new RecommendedLimits(recommendedLimits.capacity, recommendedLimits.refillRate);
            this.reasoning = reasoning == null ? null : Map.copyOf(reasoning);
        }
        
        public String getMode() {
            return mode;
        }
        
        public void setMode(String mode) {
            this.mode = mode;
        }
        
        public double getConfidence() {
            return confidence;
        }
        
        public void setConfidence(double confidence) {
            this.confidence = confidence;
        }
        
        public RecommendedLimits getRecommendedLimits() {
            return recommendedLimits == null ? null : new RecommendedLimits(recommendedLimits.capacity, recommendedLimits.refillRate);
        }
        
        public void setRecommendedLimits(RecommendedLimits recommendedLimits) {
            this.recommendedLimits = recommendedLimits == null ? null : new RecommendedLimits(recommendedLimits.capacity, recommendedLimits.refillRate);
        }
        
        public Map<String, String> getReasoning() {
            return reasoning;
        }
        
        public void setReasoning(Map<String, String> reasoning) {
            this.reasoning = reasoning == null ? null : Map.copyOf(reasoning);
        }
    }
    
    public static class RecommendedLimits {
        private int capacity;
        private int refillRate;
        
        public RecommendedLimits() {
            // For JSON deserialization.
        }
        
        public RecommendedLimits(int capacity, int refillRate) {
            this.capacity = capacity;
            this.refillRate = refillRate;
        }
        
        public int getCapacity() {
            return capacity;
        }
        
        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }
        
        public int getRefillRate() {
            return refillRate;
        }
        
        public void setRefillRate(int refillRate) {
            this.refillRate = refillRate;
        }
    }
}
