package com.company.uaa.service.mail;

import java.util.Map;

public interface MailTemplateService {
    public String render(String templateName, Map<String, Object> variables);
}
