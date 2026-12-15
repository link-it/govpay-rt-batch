package it.govpay.rt.batch.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import it.govpay.common.entity.ApplicazioneEntity;
import it.govpay.common.entity.DominioEntity;
import it.govpay.rt.batch.dto.RendicontazioneDaRecuperare;
import it.govpay.rt.batch.entity.Fr;
import it.govpay.rt.batch.entity.Rendicontazione;
import it.govpay.rt.batch.entity.SingoloVersamento;
import it.govpay.rt.batch.entity.Versamento;
import it.govpay.rt.batch.repository.RendicontazioniRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@DataJpaTest
@ActiveProfiles("integration")
@DisplayName("RendicontazioniRepository Integration Test")
class RendicontazioniRepositoryTest {

    @Autowired
    private RendicontazioniRepository rendicontazioniRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private static final String TAX_CODE = "12345678901";
    private static final String IUV = "01234567890123456";
    private static final String IUR = "IUR123456789";
    private static final LocalDateTime DATA_LIMITE = LocalDateTime.now().minusDays(90);
    private static final String COD_VERSAMENTO_ENTE = "PENDENZA-1";
    private static final String COD_APPLICAZIONE = "APP-TEST";

    /** Una sola applicazione per test: cod_applicazione e id_utenza sono unique. */
    private ApplicazioneEntity applicazione;

    @BeforeEach
    void setUp() {
        // Clean up before each test
        rendicontazioniRepository.deleteAll();
    }

    @Test
    @DisplayName("should find rendicontazione without pagamento")
    void shouldFindRendicontazioneWithoutPagamento() {
        // Given: a rendicontazione with singoloVersamento but no idPagamento
        createTestData(IUV, IUR, null);
        entityManager.flush();
        entityManager.clear();

        // When: query for rendicontazioni without pagamento
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: the record is found
        assertEquals(1, results.size());
        RendicontazioneDaRecuperare row = results.getFirst();
        assertEquals(TAX_CODE, row.codDominio());
        assertEquals(IUV, row.iuv());
        assertEquals(IUR, row.iur());
        assertEquals(COD_VERSAMENTO_ENTE, row.idPendenza());
        assertEquals(COD_APPLICAZIONE, row.idA2A());
    }

    @Test
    @DisplayName("should find rendicontazione anche quando il singolo versamento non ha pendenza (LEFT JOIN)")
    void shouldFindRendicontazioneWithoutVersamento() {
        // Given: un singolo versamento orfano, senza pendenza associata
        DominioEntity dominio = DominioEntity.builder().codDominio(TAX_CODE)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        SingoloVersamento sv = SingoloVersamento.builder().build();
        entityManager.persist(sv);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(sv)
                .iuv(IUV)
                .iur(IUR)
                .data(LocalDateTime.now())
                .idPagamento(null)
                .eseguiRecuperoRt(Boolean.TRUE)
                .build();
        entityManager.persist(rnd);
        entityManager.flush();
        entityManager.clear();

        // When
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: la riga resta candidata, con le sole colonne della pendenza nulle
        assertEquals(1, results.size());
        RendicontazioneDaRecuperare row = results.getFirst();
        assertEquals(IUV, row.iuv());
        assertNull(row.idPendenza());
        assertNull(row.idA2A());
    }

    private Versamento creaVersamento(String codVersamentoEnte) {
        if (applicazione == null) {
            applicazione = ApplicazioneEntity.builder()
                    .codApplicazione(COD_APPLICAZIONE)
                    .autoIuv(Boolean.FALSE)
                    .firmaRicevuta("0")
                    .trusted(Boolean.FALSE)
                    .idUtenza(1L)
                    .build();
            entityManager.persist(applicazione);
        }

        Versamento versamento = Versamento.builder()
                .codVersamentoEnte(codVersamentoEnte)
                .applicazione(applicazione)
                .build();
        entityManager.persist(versamento);
        return versamento;
    }

    @Test
    @DisplayName("should not find rendicontazione with pagamento")
    void shouldNotFindRendicontazioneWithPagamento() {
        // Given: a rendicontazione WITH idPagamento set
        createTestData(IUV, IUR, 12345L);
        entityManager.flush();
        entityManager.clear();

        // When: query for rendicontazioni without pagamento
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: no records found
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("should not find rendicontazione without singoloVersamento")
    void shouldNotFindRendicontazioneWithoutSingoloVersamento() {
        // Given: a rendicontazione WITHOUT singoloVersamento
        DominioEntity dominio = DominioEntity.builder().codDominio(TAX_CODE)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(null)  // No singoloVersamento
                .iuv(IUV)
                .iur(IUR)
                .data(LocalDateTime.now())
                .idPagamento(null)
                .eseguiRecuperoRt(Boolean.TRUE)
                .build();
        entityManager.persist(rnd);
        entityManager.flush();
        entityManager.clear();

        // When: query for rendicontazioni without pagamento
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: no records found (singoloVersamento is required)
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("should not find rendicontazione older than data limite")
    void shouldNotFindRendicontazioneOlderThanDataLimite() {
        // Given: a rendicontazione older than data limite
        DominioEntity dominio = DominioEntity.builder().codDominio(TAX_CODE)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        SingoloVersamento sv = SingoloVersamento.builder().build();
        entityManager.persist(sv);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(sv)
                .iuv(IUV)
                .iur(IUR)
                .data(LocalDateTime.now().minusDays(100))  // Older than 90 days
                .idPagamento(null)
                .eseguiRecuperoRt(Boolean.TRUE)
                .build();
        entityManager.persist(rnd);
        entityManager.flush();
        entityManager.clear();

        // When: query with data limite of 90 days ago
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: no records found (too old)
        assertTrue(results.isEmpty());

        // And: the same row is counted as excluded by the window (govpay-rt-batch#21 punto 2)
        assertEquals(1L, rendicontazioniRepository.countRendicontazioneEsclusaDallaFinestra(DATA_LIMITE));
    }

    @Test
    @DisplayName("should not count a candidate still inside the temporal window")
    void shouldNotCountCandidateInsideWindow() {
        // Given: a rendicontazione within the window (found by createTestData, data = now)
        createTestData(IUV, IUR, null);
        entityManager.flush();
        entityManager.clear();

        assertEquals(0L, rendicontazioniRepository.countRendicontazioneEsclusaDallaFinestra(DATA_LIMITE));
    }

    @Test
    @DisplayName("should not count a row already excluded from esegui_recupero_rt")
    void shouldNotCountRowWithEseguiRecuperoRtFalse() {
        // Given: a rendicontazione older than the window but already disabled
        DominioEntity dominio = DominioEntity.builder().codDominio(TAX_CODE)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        SingoloVersamento sv = SingoloVersamento.builder().build();
        entityManager.persist(sv);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(sv)
                .iuv(IUV)
                .iur(IUR)
                .data(LocalDateTime.now().minusDays(100))
                .idPagamento(null)
                .eseguiRecuperoRt(Boolean.FALSE)
                .build();
        entityManager.persist(rnd);
        entityManager.flush();
        entityManager.clear();

        assertEquals(0L, rendicontazioniRepository.countRendicontazioneEsclusaDallaFinestra(DATA_LIMITE));
    }

    @Test
    @DisplayName("should return results ordered by id")
    void shouldReturnResultsOrderedById() {
        // Given: multiple rendicontazioni created in reverse order
        createTestData(TAX_CODE + "_3", IUV + "_3", IUR + "_3", null);
        createTestData(TAX_CODE + "_1", IUV + "_1", IUR + "_1", null);
        createTestData(TAX_CODE + "_2", IUV + "_2", IUR + "_2", null);
        entityManager.flush();
        entityManager.clear();

        // When: query for all rendicontazioni
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: results are ordered by id (ascending)
        assertEquals(3, results.size());
        Long prevId = 0L;
        for (RendicontazioneDaRecuperare row : results) {
            Long currentId = row.id();
            assertTrue(currentId > prevId, "Results should be ordered by id ascending");
            prevId = currentId;
        }
    }

    @Test
    @DisplayName("should not find rendicontazione with eseguiRecuperoRt false")
    void shouldNotFindRendicontazioneWithEseguiRecuperoRtFalse() {
        // Given: a rendicontazione with eseguiRecuperoRt = false
        DominioEntity dominio = DominioEntity.builder().codDominio(TAX_CODE)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        SingoloVersamento sv = SingoloVersamento.builder().build();
        entityManager.persist(sv);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(sv)
                .iuv(IUV)
                .iur(IUR)
                .data(LocalDateTime.now())
                .idPagamento(null)
                .eseguiRecuperoRt(Boolean.FALSE)
                .build();
        entityManager.persist(rnd);
        entityManager.flush();
        entityManager.clear();

        // When: query for rendicontazioni without pagamento
        List<RendicontazioneDaRecuperare> results = rendicontazioniRepository.findRendicontazioneWithNoPagamento(DATA_LIMITE);

        // Then: no records found (eseguiRecuperoRt is false)
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("should disable recupero rt")
    void shouldDisableRecuperoRt() {
        // Given: a rendicontazione with eseguiRecuperoRt = true
        Rendicontazione rnd = createTestData(IUV, IUR, null);
        entityManager.flush();
        entityManager.clear();

        // When: disable recupero rt
        rendicontazioniRepository.disableRecuperoRt(rnd.getId());
        entityManager.flush();
        entityManager.clear();

        // Then: eseguiRecuperoRt is false
        Rendicontazione updated = entityManager.find(Rendicontazione.class, rnd.getId());
        assertFalse(updated.getEseguiRecuperoRt());
    }

    private Rendicontazione createTestData(String iuv, String iur, Long idPagamento) {
        return createTestData(TAX_CODE, iuv, iur, idPagamento);
    }

    private Rendicontazione createTestData(String taxCode, String iuv, String iur, Long idPagamento) {
        DominioEntity dominio = DominioEntity.builder().codDominio(taxCode)
                .abilitato(Boolean.TRUE).ragioneSociale("Test").auxDigit(0).intermediato(Boolean.TRUE).scaricaFr(Boolean.FALSE).build();
        entityManager.persist(dominio);

        Fr fr = Fr.builder().dominio(dominio).build();
        entityManager.persist(fr);

        SingoloVersamento sv = SingoloVersamento.builder().versamento(creaVersamento(COD_VERSAMENTO_ENTE)).build();
        entityManager.persist(sv);

        Rendicontazione rnd = Rendicontazione.builder()
                .fr(fr)
                .singoloVersamento(sv)
                .iuv(iuv)
                .iur(iur)
                .data(LocalDateTime.now())
                .idPagamento(idPagamento)
                .eseguiRecuperoRt(Boolean.TRUE)
                .build();
        entityManager.persist(rnd);

        return rnd;
    }
}
