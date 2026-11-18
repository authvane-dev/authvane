package com.company.uaa.model.core;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Value object representing an HTTP endpoint associated with a permission. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EndpointDefinition implements Serializable {
    private String method;
    private String path;
}
