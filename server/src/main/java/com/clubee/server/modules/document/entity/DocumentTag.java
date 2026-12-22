package com.clubee.server.modules.document.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "club_document_tag")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentTag extends BaseEntity {

	@Column(name = "document_id", nullable = false, updatable = false)
	private UUID documentId;

	@Column(name = "tag", nullable = false, length = 30, updatable = false)
	private String tag;

	public static DocumentTag of(UUID documentId, String tag) {
		DocumentTag entry = new DocumentTag();
		entry.documentId = documentId;
		entry.tag = tag;
		return entry;
	}

}
