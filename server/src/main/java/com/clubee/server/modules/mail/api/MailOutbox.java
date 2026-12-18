package com.clubee.server.modules.mail.api;

public interface MailOutbox {

	void enqueue(OutgoingMail mail);

}
