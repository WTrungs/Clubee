package com.clubee.server.modules.term.repository;

import com.clubee.server.modules.term.api.TermHistoryData;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class TermHistoryRepository {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public void insert(UUID clubId, TermHistoryData data) {
        jdbc.update("insert into term_history(term_id, club_id, captured_at, payload) values (?, ?, ?, cast(? as jsonb))",
            data.term().id(), clubId, Timestamp.from(data.capturedAt()), json.writeValueAsString(data));
    }

    public Optional<TermHistoryData> find(UUID clubId, UUID termId) {
        return jdbc.query("select payload::text from term_history where term_id = ? and club_id = ?",
            (rs, index) -> json.readValue(rs.getString(1), TermHistoryData.class), termId, clubId).stream().findFirst();
    }
}
