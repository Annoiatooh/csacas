# Csacas Kits

Plugin Paper per Minecraft 1.21.4 (Java 21) con kit persistenti, GUI staff e personalizzazione per giocatore.

## Build e installazione

```bash
mvn clean package
```

Copia `target/csacas-kits-1.0.0.jar` nella cartella `plugins/` del server Paper e riavvia. I kit e le personalizzazioni vengono salvati in `plugins/CsacasKits/kits.yml`.

## Comandi

- `/adminkit crea <nome>` — apre l'editor per creare un kit. Inserisci oggetti e armatura, quindi premi **Salva**.
- `/adminkit lista` — mostra la lista paginata; cliccando un kit ne apre l'anteprima.
- `/adminkit modifica <nome>` — modifica un kit esistente. **Salva** conferma le modifiche, **Annulla** le scarta.
- `/kit claim <nome>` — riceve gli oggetti del kit e indossa l'armatura; gli oggetti che non entrano vengono lasciati a terra.
- `/kit preview <nome>` — apre un'anteprima non modificabile.
- `/kit customize <nome>` — cambia la disposizione personale degli oggetti del kit. La personalizzazione viene salvata alla chiusura e si applica al claim successivo.

La gestione staff richiede `kits.admin` (assegnato agli operatori per impostazione predefinita). Nelle GUI di modifica si possono usare solo gli slot superiori; gli oggetti dell'inventario del giocatore non sono trasferibili nel kit.
