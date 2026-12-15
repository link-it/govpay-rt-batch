package it.govpay.rt.batch.dto;

/**
 * Rendicontazione candidata alla scansione schedulata, come la restituisce
 * {@code RendicontazioniRepository.findRendicontazioneWithNoPagamento}.
 *
 * <p>{@code idPendenza} e {@code idA2A} ({@code cod_versamento_ente} e
 * {@code cod_applicazione}) sono nulli quando la pendenza non e' risolvibile:
 * la riga resta comunque candidata al recupero.
 */
public record RendicontazioneDaRecuperare(Long id, String codDominio, String iuv, String iur,
        String idPendenza, String idA2A) {
}
