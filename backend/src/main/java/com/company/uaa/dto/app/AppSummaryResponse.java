package com.company.uaa.dto.app;

import com.company.uaa.model.enums.AppStatus;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppSummaryResponse {
    private UUID id;
    private String slug;
    private String name;
    private AppStatus status;
    private boolean primaryOwner;
}
