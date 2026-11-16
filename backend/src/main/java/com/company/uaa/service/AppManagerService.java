package com.company.uaa.service;

import com.company.uaa.dto.AppDto;
import com.company.uaa.dto.CreateAppRequest;
import com.company.uaa.model.App;
import com.company.uaa.repository.AppRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class AppManagerService {

    private final AppRepository appRepository;

    public AppManagerService(AppRepository appRepository) {
        this.appRepository = appRepository;
    }

    public List<AppDto> listApps() {
        return appRepository.findAll().stream()
                .map(app -> new AppDto(
                        app.getId(),
                        app.getSlug(),
                        app.getName(),
                        app.getDescription(),
                        app.getEmailLinkBaseUrl(),
                        app.getStatus()
                ))
                .toList();
    }

    public AppDto createApp(CreateAppRequest request) {
        if (appRepository.existsBySlug(request.slug())) {
            throw new IllegalArgumentException("App with slug '" + request.slug() + "' already exists");
        }

        App app = new App();
        app.setSlug(request.slug());
        app.setName(request.name());
        app.setDescription(request.description());
        app.setEmailLinkBaseUrl(request.emailLinkBaseUrl());
        app.setStatus("ACTIVE");

        App saved = appRepository.save(app);

        return new AppDto(
                saved.getId(),
                saved.getSlug(),
                saved.getName(),
                saved.getDescription(),
                saved.getEmailLinkBaseUrl(),
                saved.getStatus()
        );
    }
}
