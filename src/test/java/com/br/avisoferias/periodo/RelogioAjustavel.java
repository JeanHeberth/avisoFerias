package com.br.avisoferias.periodo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio controlado pelo teste, para simular a passagem dos dias. */
public class RelogioAjustavel extends Clock {

    private volatile Instant agora = Instant.EPOCH;

    public void ajustar(String instante) {
        agora = Instant.parse(instante);
    }

    @Override
    public Instant instant() {
        return agora;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(agora, zone);
    }
}
