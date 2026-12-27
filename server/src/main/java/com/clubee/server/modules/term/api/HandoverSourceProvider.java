package com.clubee.server.modules.term.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public interface HandoverSourceProvider {
    Set<HandoverItemKind> kinds();
    List<HandoverSource> load(TermView fromTerm, LocalDate today, Instant now);
}
