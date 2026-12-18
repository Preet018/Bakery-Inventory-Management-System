package com.bakery.inventory.service;

import com.bakery.inventory.entity.OtpPurpose;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailServiceImplTest {

    @Test
    void otpEmailReadsAsPlainEnglishForEveryPurpose() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailServiceImpl emailService = new EmailServiceImpl(mailSender);
        ReflectionTestUtils.setField(emailService, "brandName", "Test Bakery");

        for (OtpPurpose purpose : OtpPurpose.values()) {
            emailService.sendOtpEmail("someone@example.com", "123456", purpose);
        }

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(OtpPurpose.values().length)).send(sent.capture());

        for (SimpleMailMessage message : sent.getAllValues()) {
            assertTrue(message.getSubject().startsWith("Test Bakery - "));
            assertTrue(message.getText().contains("123456"));
            assertFalse(message.getText().contains("_"), "enum name leaked into: " + message.getText());
        }
    }

    @Test
    void maskKeepsTheDomainAndHidesMostOfTheName() {
        assertEquals("ja***@example.com", EmailMask.mask("jane.doe@example.com"));
        assertEquals("j***@example.com", EmailMask.mask("jo@example.com"));
        assertEquals("***", EmailMask.mask(null));
    }
}
