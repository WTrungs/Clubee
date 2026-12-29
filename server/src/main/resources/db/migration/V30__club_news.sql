CREATE TABLE club_news (
	id UUID NOT NULL,
	club_id UUID NOT NULL,
	title VARCHAR(150) NOT NULL,
	body VARCHAR(10000) NOT NULL,
	search_title TEXT NOT NULL,
	image_file_id UUID,
	status VARCHAR(20) NOT NULL,
	author_id UUID NOT NULL,
	published_at TIMESTAMP WITH TIME ZONE,
	hidden_at TIMESTAMP WITH TIME ZONE,
	hidden_by UUID,
	created_at TIMESTAMP WITH TIME ZONE NOT NULL,
	updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
	version BIGINT NOT NULL,
	CONSTRAINT club_news_pk PRIMARY KEY (id),
	CONSTRAINT club_news_club_fk FOREIGN KEY (club_id) REFERENCES club (id),
	CONSTRAINT club_news_status_ck CHECK (status IN ('DRAFT', 'PUBLISHED', 'HIDDEN')),
	CONSTRAINT club_news_published_ck CHECK ((status = 'DRAFT') = (published_at IS NULL)),
	CONSTRAINT club_news_hidden_ck CHECK ((status = 'HIDDEN') = (hidden_at IS NOT NULL)
		AND (status = 'HIDDEN') = (hidden_by IS NOT NULL))
);

CREATE INDEX club_news_club_ix ON club_news (club_id, status);
