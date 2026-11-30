package it.govpay.rt.batch.unit.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.ObjectMapper;

import it.gov.pagopa.pagopa_api.pa.pafornode.CtReceiptV2;
import it.govpay.rt.batch.config.RtApiClientConfig;
import it.govpay.rt.batch.service.mapper.CtReceiptV2Converter;
import it.govpay.rt.batch.utils.OffsetDateTimeAdapter;
import it.govpay.rt.client.model.CtReceiptModelResponse;

/**
 * Data di pagamento ricevuta da pagoPA: dalla risposta JSON, attraverso il mapper del batch
 * e {@link CtReceiptV2Converter}, fino al valore scritto nell'XML della ricevuta inviata a GovPay.
 * Le date senza fuso devono essere interpretate in Europe/Rome (issue #46).
 */
@DisplayName("Data di pagamento pagoPA -> XML ricevuta")
class PagoPAPaymentDateTimeTest {

    private static final ZoneId EUROPE_ROME = ZoneId.of("Europe/Rome");

    private ObjectMapper objectMapper;
    private final OffsetDateTimeAdapter adapter = new OffsetDateTimeAdapter();

    @BeforeEach
    void setUp() {
        RtApiClientConfig config = new RtApiClientConfig();
        ReflectionTestUtils.setField(config, "timezone", "Europe/Rome");
        objectMapper = config.createPagoPAObjectMapper();
    }

    private OffsetDateTime paymentDateTime(String value) {
        String json = "{\"outcome\":\"OK\",\"paymentDateTimeFormatted\":\"" + value + "\"}";
        CtReceiptModelResponse response = objectMapper.readValue(json, CtReceiptModelResponse.class);
        CtReceiptV2 receipt = CtReceiptV2Converter.toCtReceiptV2(response);
        return receipt.getPaymentDateTime();
    }

    @ParameterizedTest(name = "{0} -> XML {1}, ora italiana {2}")
    @CsvSource({
            // senza fuso: ora legale (estate)
            "2026-07-15T10:30:00,           2026-07-15T10:30:00+02:00,        2026-07-15T10:30",
            // senza fuso: estate, a cavallo della mezzanotte
            "2026-07-15T23:30:00,           2026-07-15T23:30:00+02:00,        2026-07-15T23:30",
            "2026-07-16T00:15:00,           2026-07-16T00:15:00+02:00,        2026-07-16T00:15",
            // senza fuso: ora solare (inverno), anche a cavallo della mezzanotte
            "2026-01-15T10:30:00,           2026-01-15T10:30:00+01:00,        2026-01-15T10:30",
            "2026-01-15T23:30:00,           2026-01-15T23:30:00+01:00,        2026-01-15T23:30",
            // senza fuso: millisecondi variabili e senza secondi
            "2026-07-15T10:30:45.123,       2026-07-15T10:30:45.123+02:00,    2026-07-15T10:30:45.123",
            "2026-07-15T10:30:45.123456,    2026-07-15T10:30:45.123456+02:00, 2026-07-15T10:30:45.123456",
            "2026-07-15T10:30,              2026-07-15T10:30:00+02:00,        2026-07-15T10:30",
            // fuso esplicito: viene mantenuto
            "2026-07-15T10:30:00+02:00,     2026-07-15T10:30:00+02:00,        2026-07-15T10:30",
            "2026-01-15T10:30:00+01:00,     2026-01-15T10:30:00+01:00,        2026-01-15T10:30",
            "2026-07-15T10:30:00.5+02:00,   2026-07-15T10:30:00.5+02:00,      2026-07-15T10:30:00.5",
            // UTC
            "2026-07-15T08:30:00Z,          2026-07-15T08:30:00Z,             2026-07-15T10:30",
            "2026-07-15T22:30:00Z,          2026-07-15T22:30:00Z,             2026-07-16T00:30",
            "2026-01-15T09:30:00.123Z,      2026-01-15T09:30:00.123Z,         2026-01-15T10:30:00.123",
            // cambio d'ora: 02:30 non esiste il 29/03 (spostata alle 03:30), e' doppia il 25/10 (prima occorrenza)
            "2026-03-29T02:30:00,           2026-03-29T03:30:00+02:00,        2026-03-29T03:30",
            "2026-10-25T02:30:00,           2026-10-25T02:30:00+02:00,        2026-10-25T02:30",
            "2026-10-25T03:30:00,           2026-10-25T03:30:00+01:00,        2026-10-25T03:30",
    })
    @DisplayName("la data di pagamento corrisponde all'ora italiana del pagamento")
    void dataDiPagamentoInOraItaliana(String fromPagoPA, String expectedXml, String expectedRomeTime) {
        OffsetDateTime paymentDateTime = paymentDateTime(fromPagoPA);

        assertEquals(expectedXml, adapter.marshal(paymentDateTime));
        assertEquals(LocalDateTime.parse(expectedRomeTime),
                paymentDateTime.atZoneSameInstant(EUROPE_ROME).toLocalDateTime());
    }

    @Test
    @DisplayName("data di pagamento assente")
    void dataDiPagamentoAssente() {
        CtReceiptModelResponse response = objectMapper.readValue("{\"outcome\":\"OK\"}", CtReceiptModelResponse.class);

        assertNull(CtReceiptV2Converter.toCtReceiptV2(response).getPaymentDateTime());
    }

    @Test
    @DisplayName("data di pagamento non valida")
    void dataDiPagamentoNonValida() {
        assertThrows(Exception.class, () -> paymentDateTime("2026-02-30T10:30:00"));
        assertThrows(Exception.class, () -> paymentDateTime("not-a-date"));
    }
}
