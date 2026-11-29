package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.HealthResponse;
import org.springframework.stereotype.Service;

/**
 * Application service responsible for backend service status checks.
 */
@Service
public class HealthService {

    public HealthResponse getHealthStatus() {
        return new HealthResponse("UP", "RideMitra Backend");
    }
}
