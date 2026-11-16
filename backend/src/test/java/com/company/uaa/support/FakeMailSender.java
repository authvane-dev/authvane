package com.company.uaa.support;

import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailSender;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class FakeMailSender implements MailSender {

    private final List<MailMessage> sentMessages = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void send(MailMessage message) {
        sentMessages.add(message);
    }

    public List<MailMessage> getSentMessages() {
        return Collections.unmodifiableList(sentMessages);
    }

    public void clear() {
        sentMessages.clear();
    }
}
