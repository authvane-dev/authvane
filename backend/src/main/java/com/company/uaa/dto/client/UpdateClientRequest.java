package com.company.uaa.dto.client;

import com.company.uaa.model.enums.ClientStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateClientRequest {

    @Size(max = 150)
    private String name;

    private List<String> allowedOrigins;

    private ClientStatus status;
}
