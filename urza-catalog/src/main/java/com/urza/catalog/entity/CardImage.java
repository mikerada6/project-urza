package com.urza.catalog.entity;

import com.urza.common.enums.printing.ImageFormat;
import com.urza.common.enums.printing.ImageStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "card_images")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_printing_id", nullable = false)
    private CardPrinting cardPrinting;

    @Column(name = "face_index", nullable = false)
    @Builder.Default
    private Integer faceIndex = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "image_type", nullable = false, columnDefinition = "mtg_image_format")
    private ImageFormat imageType;

    @Column(name = "remote_url", nullable = false, columnDefinition = "TEXT")
    private String remoteUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", columnDefinition = "img_status")
    private ImageStatus status;

    @Column(name = "local_path", columnDefinition = "TEXT")
    private String localPath;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "error_log", columnDefinition = "TEXT")
    private String errorLog;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
