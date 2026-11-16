package com.company.uaa.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "apps")
public class App extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String slug;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "email_link_base_url", length = 500)
    private String emailLinkBaseUrl;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getEmailLinkBaseUrl() {
        return emailLinkBaseUrl;
    }

    public void setEmailLinkBaseUrl(String emailLinkBaseUrl) {
        this.emailLinkBaseUrl = emailLinkBaseUrl;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
