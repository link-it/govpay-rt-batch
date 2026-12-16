# Release Notes

## 2.0.4 — 2026-12-16

Release di manutenzione per **GovPay 3.10**: pulizia del codice segnalata dall'analisi statica (regole fb-contrib). Nessuna modifica di comportamento.

### Qualità del codice (Sonar)
- Le query `findRiferimentoPendenza` (`RptRepository`) e `findRendicontazioneWithNoPagamento` (`RendicontazioniRepository`) restituiscono i record `RiferimentoPendenza` e `RendicontazioneDaRecuperare` al posto di righe `Object[]`: `PendenzaResolver` e `RtRetrieveReader` leggono i campi per nome, senza indici costanti né cast (fb-contrib:CLI_CONSTANT_LIST_INDEX). Tolto `convertToLong` di `RtRetrieveReader`, non più necessario.
- Test: `Boolean.TRUE`/`Boolean.FALSE` per i campi `Boolean` delle entità e charset esplicito in `String.getBytes`.

### Compatibilità
- Nessun cambiamento: Java 21, `govpay-bom` 2.0.6 e `govpay-common` 2.0.5 come nella 2.0.3. Configurazione, database e immagine Docker invariati.

## 2.0.3 — 2026-12-14

Release di manutenzione per **GovPay 3.10**: pipeline di build più leggibile in caso di errore e pulizia dei test segnalata da Sonar. Nessuna modifica al codice dell'applicazione né al suo comportamento.

### Pipeline
- Le versioni del progetto e del plugin OWASP, nel job `build` e nella verifica del tag del job `release`, si leggono con `help:evaluate -Doutput`: un errore di Maven ora compare nel log, mentre prima il passo poteva fallire dopo minuti senza alcun messaggio.

### Qualità del codice (Sonar)
- Esclusi gli script della pipeline (`.github`) dall'analisi Sonar, come in `govpay-fdr-batch`: non fanno parte del prodotto.
- Corrette 27 segnalazioni minori nei test: test parametrizzati al posto di test duplicati, matcher `eq(...)` superflui, dichiarazioni `throws` e import inutilizzati.

### Compatibilità
- Nessun cambiamento: Java 21, `govpay-bom` 2.0.6 e `govpay-common` 2.0.5 come nella 2.0.2. Configurazione, database e immagine Docker invariati.

## 2.0.2 — 2026-12-12

Release di manutenzione per **GovPay 3.10**: correzione delle issue segnalate da SonarCloud. Nessuna modifica di comportamento.

### Correzioni — Qualità del codice (SonarCloud)
- `GovpayClient`: il logger è `static final` (java:S9438).
- `RtApiClientConfig`: riformulato un commento che veniva scambiato per codice commentato (java:S125).
- `ClusterIdConfigTest`: soppressa la segnalazione java:S2187, perché i test sono nelle classi `@Nested`.

### Compatibilità
- Nessun cambiamento: Java 21, `govpay-bom` 2.0.6 e `govpay-common` 2.0.5 come nella 2.0.1. Configurazione, database e immagine Docker invariati.

## 2.0.1 — 2026-12-07

Release per **GovPay 3.10.0**: recupero puntuale delle ricevute richiesto dall'operatore, metadati Spring Batch persistiti su database, correzioni al recupero automatico, date delle ricevute in ora `Europe/Rome`, isolamento `READ_COMMITTED`, metriche di esecuzione, scansione dell'immagine Docker e allineamento a `govpay-bom` 2.0.6 / `govpay-common` 2.0.5.

### Novità — Recupero puntuale delle ricevute (#17)
Un operatore può chiedere il recupero di una ricevuta specifica dalla console (`POST /ricevute/recuperi` di [govpay-console-api](https://github.com/link-it/govpay-console-api)), anche per pagamenti fuori dalla finestra del recupero automatico.
- La console inserisce la richiesta nella tabella `rt_recuperi` e avvia il batch con `GET /api/batch/run`; se l'avvio fallisce la richiesta resta in tabella ed è raccolta all'esecuzione successiva.
- Il job `rtRetrieveJob` ha due step nuovi dopo il recupero automatico: `rtRecuperoPuntualeStep` elabora le righe con `esito` nullo, senza limite di età del pagamento; `rtRecuperoRetentionStep` cancella le righe elaborate senza successo dopo `govpay.batch.recupero-puntuale.retention-giorni` giorni (default 7).
- Esito sulla riga: cancellata se la ricevuta è accettata da GovPay (anche con `PAA_RECEIPT_DUPLICATA`); `NON_DISPONIBILE` se pagoPA risponde `404`; `MBT_ALLEGATO_MANCANTE` se la ricevuta di una marca da bollo arriva senza allegato, che non viene inviata a GovPay per non acquisire un pagamento incompleto; `ERRORE` negli altri casi. La console legge l'esito dalla riga.
- Il controllo sulla marca da bollo senza allegato vale anche per il recupero automatico: la ricevuta non è inviata a GovPay ed è registrato un evento nel Giornale degli Eventi.
- Le chiamate a pagoPA sono ritentate in caso di errore HTTP o di rete (es. `429`) fino a `govpay.batch.recupero-puntuale.max-retries` volte (default 3), con attesa crescente da 2 a 10 secondi.
- L'invio a GovPay porta l'header `GOVPAY-ON-BEHALF-OF` con il principal dell'operatore che ha chiesto il recupero.

### Novità — Esercizio e monitoraggio
- **Metriche Prometheus** su `/actuator/prometheus` (#13), con le metriche di esecuzione dei batch `govpay_batch_*` e il tag `nodo` (govpay-common#32).
- **`govpay.batch.enabled`** spegne lo scheduler interno: con `false` il job non parte ai tick, mentre `/run` e il profilo `cron` restano disponibili.
- **Transaction ID e Correlation ID** in ogni riga di log (BP-LOG-3). Un avvio manuale via REST resta correlato alla richiesta dell'operatore.
- **Livelli di log modificabili a runtime** (BP-LOG-1), letti dalla riga `log_level` della tabella `configurazione` condivisa con gli altri componenti.
- **API REST del batch** allineata a quella degli altri batch: `GET /api/batch/info` restituisce nome e descrizione del batch.
- **Profilo `war`** installabile su application server, con il datasource JNDI (`spring.datasource.jndi-name`).

### Correzioni — Recupero automatico (#21)
- Un `404` di pagoPA (ricevuta non ancora disponibile) non spegne più `esegui_recupero_rt`: la rendicontazione resta candidata ed è ritentata alle esecuzioni successive, finché è nella finestra temporale. Prima veniva abbandonata al primo tentativo.
- Le rendicontazioni ancora da recuperare uscite dalla finestra `govpay.batch.finestra-temporale` sono contate e segnalate nel log a ogni esecuzione, invece di sparire in silenzio.
- Tolto il watermark `lastProcessedId`, che non veniva mai letto: ogni esecuzione rileggeva comunque tutte le rendicontazioni.

### Correzioni — Data di pagamento in ora `Europe/Rome` (#46)
Il mapper delle risposte pagoPA usa l'`OffsetDateTimeDeserializer` di `govpay-common`:
- le date senza fuso sono lette in ora `Europe/Rome` con l'ora legale: prima avevano `+01:00` fisso e d'estate la data di pagamento inviata a GovPay risultava **un'ora avanti**, con cambio di giorno dopo le 23;
- le date inesistenti (es. 30 febbraio) sono rifiutate: prima venivano spostate;
- i valori che non sono testo sono rifiutati: prima diventavano `null` senza errore.

### Correzioni — Giornale degli Eventi
- `idPendenza` e `idA2A` valorizzati in tutti gli eventi del recupero (#29).
- Il fault restituito da GovPay su `paSendRTV2` è registrato in JSON (#40): prima il dettaglio riportava solo il nome della classe `CtFaultBean`.
- Una risposta vuota di GovPay su `paSendRTV2` produce un evento KO invece di un errore non gestito.

### Correzioni — Batch
- **Metadati Spring Batch su database**: l'auto-configuration di `govpay-common` sostituisce il `ResourcelessJobRepository` di Spring Boot 4 con un repository JDBC. Diventano effettivi la guardia anti-concorrenza fra nodi, la soglia `govpay.batch.stale-threshold-minutes` e gli endpoint delle esecuzioni.
- **Cluster-id del nodo come default**: fuori dal container il default era la costante `GovPay-RT-Batch`, uguale su tutti i nodi. Ora, se `govpay.batch.cluster-id` non è impostata, si usa il nome dell'host.
- **Rimosso il `RunIdIncrementer`**: con Spring Batch 6 faceva perdere i parametri `ClusterID`, `TriggerType` e `CorrelationID` e produceva un ERROR all'avvio.

### Database
- **Isolamento `READ_COMMITTED`** del pool Hikari, come il core GovPay (#44). Prima valeva il default del database (`REPEATABLE-READ` su MySQL).
- **Schemi Spring Batch dalla libreria**: gli `schema-<vendor>.sql`, i drop e gli script di `migration/` sono estratti da `spring-batch-core` in `/opt/sql/spring-batch` e seguono la versione di Spring Batch del BOM. Lo schema precedente di questo repository era fermo alla sequence `BATCH_JOB_SEQ`, mentre Spring Batch 6 usa `BATCH_JOB_INSTANCE_SEQ`. MariaDB usa il proprio schema invece di quello MySQL.
- **Svecchiamento dei metadati batch** da `govpay-common` in `/opt/sql/cleanup`: `spring-batch-cleanup.sh -d <data>` cancella le esecuzioni anteriori alla data (`-n` stampa il SQL senza eseguirlo). Va eseguito a batch fermi.

### Docker
- Runtime **JDK 25** (`eclipse-temurin:25-jre-alpine`); il codice resta compilato per Java 21.
- **Scansione dell'immagine** con Trivy e Grype prima della pubblicazione (#30): non viene pubblicata un'immagine con vulnerabilità `CRITICAL` o `HIGH` correggibili. Dettagli in [docker/SCANSIONE.md](docker/SCANSIONE.md). Oltre all'immagine base, a runtime sono installati solo `bash`, `netcat-openbsd` e `tzdata`.
- L'entrypoint e `init_rt_db.sh` non usano più `set -x`, che scriveva la password del database in `/tmp/entrypoint_debug.log`; il file rc di SqlTool con la password è cancellato all'uscita.
- `init_rt_db.sh`: su Oracle lo schema batch non viene più rieseguito a ogni avvio; con `GOVPAY_RT_READY_DB_CHECK_SKIP=TRUE` la creazione dello schema funziona; un primo tentativo fallito sulla porta del database non chiude più lo script.
- `SCHEDULER_RTRETRIEVEJOB_FIXEDDELAYSTRING` impostata direttamente ha la precedenza su `GOVPAY_RT_BATCH_INTERVALLO_CRON`; un intervallo non numerico o zero blocca l'avvio con un errore.
- Rimosse le variabili mai lette: `PAGOPA_RT_*`, `GOVPAY_BATCH_THREAD_POOL_SIZE`, `GOVPAY_BATCH_CHUNK_SIZE`, `GOVPAY_BATCH_SKIP_LIMIT`, `LOGGING_DIRECTORYPATH`, `LOGGING_FILEPREFIX`.
- Immagine di sviluppo `linkitaly/govpay-rt-batch-dev`, pubblicata a ogni push su `main` con la versione `SNAPSHOT`.

### Sicurezza
- Password del database non più scritta nei log e nei file temporanei del container (vedi *Docker*).
- SBOM CycloneDX caricato su Dependency-Track a ogni rilascio, insieme a quello dell'immagine.
- Analizzatore OSS Index di OWASP Dependency-Check disattivato di default (via `govpay-bom` 2.0.6): l'analisi usa il database NVD.

### Aggiornamenti dipendenze
- `govpay-bom` da **2.0.1** a **2.0.6**: Spring Boot 4.1.3, Spring Framework 7.0.11, Spring Batch 6.0.6, Spring Security 7.1.3, Hibernate 7.4.17, Jackson 3.3.0, Logback 1.6.8.
- `govpay-common` da **2.0.0** a **2.0.5**.
- Il build richiede **Maven 3.8.1** o successivo.
- Nel `pom.xml` non restano riferimenti a versioni `SNAPSHOT`.

### Test
Suite completa verde: **254 test, 0 failures, 0 errors, 0 skipped**. Nei profili di test il JobRepository JDBC resta disattivato (`govpay.batch.job-repository.jdbc.enabled=false`): le suite non coprono la configurazione di produzione dei metadati batch.

### Aggiornamento dalla 2.0.0
- **Tabella `rt_recuperi`**: il recupero puntuale la legge a ogni esecuzione. Va creata con gli script di installazione di govpay-console-api prima di avviare questa versione.
- **Schema Spring Batch**: i metadati ora sono persistiti su database e richiedono lo schema di Spring Batch 6. Sui database creati con gli script delle versioni precedenti applicare lo script di `/opt/sql/spring-batch/migration/6.0/` per il proprio DBMS. Le righe crescono a ogni esecuzione: pianificare lo svecchiamento periodico. Gli schemi della libreria non hanno gli indici aggiuntivi che c'erano negli script di questo repository.
- **Variabile del timeout del pool**: nei Dockerfile `SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT` diventa `SPRING_DATASOURCE_HIKARI_CONNECTIONTIMEOUT`. Chi usa la vecchia variabile nella propria configurazione deve rinominarla: con il trattino basso l'avvio fallisce con `The configuration of the pool is sealed once started`.
- **Cluster-id**: nei deploy fuori dal container, se `govpay.batch.cluster-id` non è impostata, il cluster-id (anche negli eventi del GDE) passa da `GovPay-RT-Batch` al nome dell'host. Nel container non cambia nulla.

## 2.0.0 — 2026-07-10

Major release: migrazione dello stack a **Spring Boot 4.1 / Spring Framework 7 / Spring Batch 6** e a **Jackson 3**.

### Aggiornamenti dipendenze
- `govpay-bom` aggiornato a **2.0.1** (parent BOM) — porta Spring Boot **4.1.0**, Spring Framework **7.0.8** e Jackson **3.1.4**.
- `govpay-common` aggiornato a **2.0.0**.
- `hibernate-jpamodelgen`: aggiunta versione esplicita (`${hibernate.version}`) alla dipendenza `provided`, non più gestita dal BOM.

### Migrazione Spring Batch 6
- Riorganizzazione dei package `org.springframework.batch.core.*`: `Job`/`JobExecution`/`JobParameters*` → sottopackage `job`/`job.parameters`, `Step*`/`StepExecution` → `step`, i listener → `listener`, `ItemReader`/`ItemWriter`/`Chunk`/`ExecutionContext`/`RepeatStatus` → `org.springframework.batch.infrastructure.*`.
- `JobExplorer` rimosso: interrogazione dei job ora tramite `JobRepository` (`getJobInstances`/`getJobExecutions`).
- `JobLauncher` → `JobOperator` (`start(Job, JobParameters)`).
- `JobParametersInvalidException` → `InvalidJobParametersException`; eccezioni di restart/concorrenza spostate in `org.springframework.batch.core.launch`.
- `JobExecution.getJobId()` → `getJobInstanceId()`; `getId()` ora restituisce `long`.

### Migrazione Spring Boot 4
- `@EntityScan` spostato in `org.springframework.boot.persistence.autoconfigure`.
- Slice di test `@DataJpaTest` spostato in `org.springframework.boot.data.jpa.test.autoconfigure` (nuova dipendenza di test `spring-boot-data-jpa-test`).

### Migrazione Jackson 3 (`tools.jackson`)
- `ObjectMapper`, serializer/deserializer custom e feature migrati da `com.fasterxml.jackson` a `tools.jackson`.
- `RtApiClientConfig`: costruzione dell'`ObjectMapper` (ora immutabile) tramite `JsonMapper.builder()`; le feature enum sono state spostate in `EnumFeature`/`DateTimeFeature`.
- `RtApiService`: converter HTTP `MappingJackson2HttpMessageConverter` → `JacksonJsonHttpMessageConverter`.
- Client REST generato da OpenAPI: generato per Jackson 3 tramite le opzioni `useSpringBoot4=true` e `useJackson3=true` dell'`openapi-generator-maven-plugin`.

### Compatibilità
- **Breaking change**: aggiornamento major. Richiede runtime allineato a Spring Boot 4 / Jackson 3.
- Estensioni o integrazioni che dipendono dai vecchi package Spring Batch, da `JobLauncher`/`JobExplorer` o da `com.fasterxml.jackson.databind` lato applicazione devono essere aggiornate di conseguenza.

## 1.0.3 — 2026-05-12

Release di manutenzione: pulizia della configurazione di logging applicativa.

### Configurazione
- **Rimosse le direttive `logging.level.*` da `application.properties`**:
  - `logging.level.root=INFO`
  - `logging.level.it.govpay.rt.batch=DEBUG`
  - `logging.level.org.springframework.batch=DEBUG`
  - `logging.level.org.springframework.web.client=DEBUG`
  - `logging.level.com.fasterxml.jackson=DEBUG` (residuo di debug puntuale)

  La configurazione di logging è ora demandata al runtime (variabili d'ambiente, profili dedicati o configurazione esterna). Per ripristinare livelli verbosi in ambienti specifici, sovrascrivere via `LOGGING_LEVEL_*` o tramite profilo dedicato (`application-<profilo>.properties`). I file di test mantengono la propria configurazione di logging dedicata in `application-integration.properties`.

### Compatibilità
Nessuna breaking change a livello di codice. Possibile impatto operativo: chi si appoggiava ai livelli `DEBUG` hard-coded in produzione deve ora abilitarli esplicitamente via env var o configurazione esterna.

## 1.0.2 — 2026-05-06

Release di manutenzione: aggiornamento dipendenze GovPay e potenziamento della pipeline di build/release.

### Aggiornamenti dipendenze
- `govpay-bom` aggiornato a **1.1.3** (parent BOM).
- `govpay-common` aggiornato a **1.1.2**.

### Pipeline
- **SBOM CycloneDX**: aggiunto job `sbom` che genera l'SBOM aggregato (formati `json` + `xml`, schema 1.6) tramite `cyclonedx-maven-plugin`. Eseguito su push su `main`/tag o su richiesta esplicita (`vars.FORCE_SBOM_JOB`); disattivabile con `vars.DISABLE_SBOM_JOB`. L'SBOM viene incluso nel ZIP `release-reports` sotto `reports/sbom/`.
- **OSV Scanner**: aggiunto job `osv-scan` (Google OSV Scanner) eseguito su `main`/tag con fallimento bloccante. Il report SARIF è incluso nel ZIP `release-reports` sotto `reports/osv/`.
- **Cache OWASP Dependency-Check**: chiave basata sulla data e flag `NOUPDATE_FLAG` per saltare l'aggiornamento NVD quando la cache è della stessa giornata.
- **Workflow `refresh-owasp-db`**: aggiornamento notturno della cache NVD per ridurre la latenza dei job di build.
- **Reports ZIP unico**: tutti i report (OWASP, JaCoCo, OSV, licenze, SBOM) collezionati in `release-reports-<tag>.zip` allegato alla GitHub Release.
- **Bump action GitHub**: `actions/upload-artifact` e `actions/download-artifact` portati a v7.
- **Fix step "Zip SQL files"**: aggiunto `mkdir -p target` per creare la cartella di output prima dello zip (il job parte da un checkout pulito senza `target/`).

### Codice
- `GdeService`: aggiunto override di `getConfigurazioneComponente(ComponenteEvento, Giornale)` per allineamento al nuovo contratto di `AbstractGdeService` introdotto in `govpay-common` 1.1.2 (mapping `ComponenteEvento` → `GdeInterfaccia` tramite i getter del `Giornale`).
- Aggiunti script SQL di svecchiamento delle tabelle Spring Batch (`spring-batch-cleanup.sql`) per tutti i database supportati (PostgreSQL, MySQL, Oracle, SQL Server, HSQLDB).

### Compatibilità
Nessuna breaking change. Aggiornamento drop-in rispetto alla 1.0.1.
