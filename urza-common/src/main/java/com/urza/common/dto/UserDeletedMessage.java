package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Message DTO for user deletion events.
 * Sent by User service when a user is deleted.
 * Consumed by Collection and Market to clean up user data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserDeletedMessage implements Serializable {

    private Long userId;
    private String username;

    @Builder.Default
    private LocalDateTime deletedAt = LocalDateTime.now();
}
