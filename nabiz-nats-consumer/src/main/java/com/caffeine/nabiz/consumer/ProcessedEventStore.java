package com.caffeine.nabiz.consumer;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProcessedEventStore {

    private final JdbcTemplate jdbc;

    /**
     * Olayi sahiplenmeyi dener. Ayni {@code eventId} iki kez geldiginde ikinci
     * cagri false doner.
     * <p>
     * Dedup karari "once SELECT sonra INSERT" ile degil, unique constraint'e
     * yaslanan tek atomik ifadeyle veriliyor: iki tuketici replicasi ayni olayi
     * ayni anda islese bile yalnizca biri true alir. Repo genelindeki ilkenin
     * (dogruluk uygulama kodunda degil DB kisitinda) tuketici tarafindaki
     * karsiligi.
     *
     * @return ilk kez goruluyorsa true; daha once islenmisse false
     */
    public boolean claim(String eventId) {
        int inserted = jdbc.update("""
                INSERT INTO nabiz_consumer.processed_events (event_id, processed_at)
                VALUES (?, now())
                ON CONFLICT (event_id) DO NOTHING
                """, eventId);
        return inserted == 1;
    }

}
