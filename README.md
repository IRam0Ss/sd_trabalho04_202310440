<div align="center">

<img src="view/edenIcon.png" alt="Logo E.D.E.N. P2P" width="140" />

# E.D.E.N. P2P — Chat com Grupos Peer-to-Peer Puro

**Sistema distribuído de mensageria instantânea em arquitetura Peer-to-Peer (P2P) pura, sem servidor central e sem nó líder, com replicação integral da estrutura de controle, validação de consistência por CRC32 e interface gráfica completa em JavaFX.**

![Java 8](https://img.shields.io/badge/Java-JDK%208%20(FX)-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Arquitetura](https://img.shields.io/badge/Arquitetura-P2P%20Puro%20(Sem%20Servidor)-5b6623?style=for-the-badge)
![Transporte](https://img.shields.io/badge/Transporte-TCP%20%2B%20UDP%20Sockets-2e3a14?style=for-the-badge)
![Consistência](https://img.shields.io/badge/Consist%C3%AAncia-Replica%C3%A7%C3%A3o%20%2B%20CRC32-8a9b3a?style=for-the-badge)
![UESB](https://img.shields.io/badge/UESB-Sistemas%20Distribu%C3%ADdos-1a1e0b?style=for-the-badge)

[Visão Geral](#-visão-geral) •
[Tour Visual](#-tour-visual-da-aplicação) •
[Arquitetura P2P](#-arquitetura-e-protocolo-p2p) •
[Estrutura do Projeto](#-estrutura-do-projeto) •
[Como Executar](#-como-compilar-e-executar) •
[Logs & Debug](#-observabilidade-e-logs-em-tempo-real) •
[Roteiro de Testes](#-roteiro-completo-de-testes-3-peers)

</div>

---

## 📋 Visão Geral

O **E.D.E.N. P2P** (*Trabalho 04 — Sistemas Distribuídos, CCComp / DCET / UESB*) evolui o sistema de chat temático **E.D.E.N.** abandonando completamente o paradigma Cliente-Servidor e qualquer forma de particionamento/liderança centralizada.

Cada instância iniciada via `java Principal` opera como um **peer autônomo completo** (simultaneamente servidor e cliente na mesma porta TCP/UDP), mantendo localmente uma **cópia integral e sincronizada da estrutura de controle** da rede (grupos, membros com `nome`, `IP` e `porta`, peers ativos e lista de bloqueios).

### Principais Características

| Recurso | Implementação no E.D.E.N. P2P |
| :--- | :--- |
| **Topologia Simétrica** | Zero servidor central e zero nó eleito; qualquer peer pode servir de ponto de *bootstrap* e a rede segue operando normalmente se o 1º peer sair ou cair. |
| **Estrutura Replicada (2 Camadas)** | **ED Primária** (mapa de grupos) → **ED Secundária** (membros de cada grupo com `nome`, `IP` e `porta`), protegida por sincronização (`synchronized`) e validada via **Hash CRC32** canônico. |
| **Descoberta Automática na LAN** | **Discovery UDP** (portas `9876..9895`) localiza peers ativos na rede local ou localhost sem configuração manual, com suporte opcional a *bootstrap* manual (`IP:Porta`). |
| **Detecção Real de IP LAN** | Seleção inteligente da interface IPv4 física (Wi-Fi / Ethernet), filtrando adaptadores virtuais (Docker, WSL, Hyper-V, VirtualBox, VMware, VPN) e evitando o registro incorreto em `127.0.0.1` em redes reais. |
| **Protocolo Híbrido TCP + UDP** | **TCP** com ACK síncrono para controle, *Deep Snapshot* e propagação 1-salto sem loops; **UDP** direto ponto a ponto na mesma porta para mensagens de grupo, privadas, modo VU e recibos `CONFIRM`. |
| **Mensageria Avançada na GUI** | Chat em grupos, chat privado (`PVT`), **Visualização Única (`🔒 VU`)**, bloqueio mútuo, rastreamento de ticks (`🕒` → `✓` → `✓✓` lima → `✓✓` verde neon → `✕`), inspetor visual da estrutura (`◈ Estrutura P2P`) e tutorial interativo (*Coach Marks*). |
| **Tolerância a Quedas Abruptas** | Falhas em conexões TCP ou ausência de recibo UDP `CONFIRM` (`1200ms`) disparam sonda TCP `PING`; confirmada a queda, o peer inativo é removido localmente e `PEER_SAIU(QUEDA)` é propagado aos peers vivos. |
| **Compartilhamento LAN Integrado** | Utilitário `CompartilharArquivos.java` sobe um servidor HTTP leve na rede local para distribuir o `.zip` completo do projeto ou arquivos individuais direto pelo navegador via IP. |

---

## 📸 Tour Visual da Aplicação

Todas as capturas abaixo foram geradas com a aplicação **real em execução** na rede local (`10.20.3.36`) com **3 peers simultâneos** (`marlos :5001`, `marta :5002` e `andrei :5003`) trocando pacotes TCP e UDP reais.

### 1. Tela Inicial e Descoberta Automática P2P (Discovery UDP)

Ao abrir o primeiro peer (`marlos`), nenhum outro nó responde à sondagem UDP e ele inicia automaticamente a rede P2P na porta `5001` usando seu IP real da LAN. Ao abrir o segundo peer (`marta`), o **Discovery UDP** encontra `marlos @ 10.20.3.36:5001` automaticamente na tela de login — bastando digitar o codinome e clicar em **Conectar ao Jardim**.

| Tela de Abertura (`E.D.E.N.`) | Login com Discovery UDP Ativo (2º Peer) |
| :---: | :---: |
| ![Tela inicial E.D.E.N.](docs/screenshots/01_splash_eden.png) | ![Tela de login com Discovery P2P](docs/screenshots/02_login_discovery_p2p.png) |

---

### 2. Chat em Grupo Direto via UDP & Rastreamento de Ticks em Tempo Real

Na tela principal, a **barra superior de observabilidade** exibe continuamente a identidade do peer (`IP:porta`), o botão **`◈ Estrutura P2P`** e o resumo ao vivo da malha (`peers`, `grupos` e `CRC32`). As mensagens enviadas em grupo consultam a **ED Secundária local** e são disparadas diretamente via UDP para cada membro, sem intermediários.

![Chat em grupo P2P com 3 peers](docs/screenshots/03_chat_grupo_p2p.png)

> **Legenda dos Ticks em Tempo Real (visível acima):**
> - `🕒` **Enviando** — pacote sendo serializado e disparado.
> - `✓` **Disparado** — enviado diretamente na malha P2P via UDP.
> - `✓✓` *(lima)* **Entregue (`CONFIRM Status 2`)** — todos os destinatários receberam o datagrama (como na mensagem `🔒 VU` acima, ainda não aberta pelos destinatários).
> - `✓✓` *(verde neon)* **Lido por todos (`CONFIRM Status 3`)** — todos os membros do grupo leram a mensagem.
> - `✕` *(vermelho)* **Falha / Bloqueio** — peer offline ou bloqueio mútuo ativo.

---

### 3. Inspetor da Estrutura de Controle Replicada & Prova de Consistência (`CRC32`)

Clicando em **`◈ Estrutura P2P`** na barra superior, qualquer peer exibe (e imprime no terminal) sua cópia local completa da **ED Primária** (grupos), **ED Secundária** (membros com IP e porta), lista de peers ativos e o **Hash CRC32** determinístico.

![Modal da Estrutura de Controle Local P2P](docs/screenshots/04_estrutura_controle_p2p.png)

#### Comparativo Lado a Lado: Peer A (`marlos :5001`) vs Peer B (`marta :5002`)

A captura simultânea abaixo comprova a **consistência exata entre as réplicas**: tanto na barra superior quanto dentro do inspetor, `marlos` e `marta` apresentam exatamente os mesmos 3 peers, os mesmos 2 grupos (`redes2` e `sd`) e o **mesmo `Hash CRC32: 0x6803D419`**.

![Prova de consistência CRC32 lado a lado entre marlos e marta](docs/screenshots/05_paridade_crc32_peers.png)

---

### 4. Canal Privado Direto (`PVT`), Bloqueio Mútuo e Visualização Única (`🔒 VU`)

Clicar em qualquer peer na lista **Usuários Online** abre uma conversa privada ponto a ponto (`UDP` direto) com controle de **`⊘ Bloquear`** (propagado via TCP para bloquear o tráfego mutuamente). Quando o remetente ativa **`🔒 VU`**, o destinatário recebe um cartão lacrado que abre uma única vez em modal protegido e expira permanentemente ao confirmar leitura (disparando `CONFIRM Status 3` ao autor).

| Conversa Privada (`PVT`) com Cartão `🔒 VU` Lacrado | Modal de Visualização Única (Acesso Único) |
| :---: | :---: |
| ![Chat privado direto via UDP](docs/screenshots/06_chat_privado_pvt.png) | ![Modal de Visualizacao Unica](docs/screenshots/07_modal_vu_aberto.png) |

---

### 5. Tutorial Interativo Guiado (*Coach Marks*)

Pelo botão **`? Iniciar Tutorial`** na barra lateral, novos usuários podem percorrer um guia passo a passo de 8 etapas (`TutorialOverlay`) com recorte iluminado sobre cada área funcional da interface.

![Tutorial interativo Coach Marks](docs/screenshots/08_tutorial_interativo.png)

---

## 🏗️ Arquitetura e Protocolo P2P

### Topologia em Malha Completa (*Full Mesh P2P*)

Não existe servidor nem coordenador. Cada peer abre **simultaneamente** um `ServerSocket` TCP e um `DatagramSocket` UDP **na mesma porta** (alocada automaticamente a partir da `5001`), além de um farol de Discovery UDP (faixa `9876..9895`).

```mermaid
flowchart LR
    subgraph P1["Peer A — marlos (10.20.3.36:5001)"]
        E1[("EstruturaControle\nCRC32: 0x6803D419")]
        T1["TCP :5001 (Controle)\nUDP :5001 (Chat/CONFIRM)"]
    end

    subgraph P2["Peer B — marta (10.20.3.36:5002)"]
        E2[("EstruturaControle\nCRC32: 0x6803D419")]
        T2["TCP :5002 (Controle)\nUDP :5002 (Chat/CONFIRM)"]
    end

    subgraph P3["Peer C — andrei (10.20.3.36:5003)"]
        E3[("EstruturaControle\nCRC32: 0x6803D419")]
        T3["TCP :5003 (Controle)\nUDP :5003 (Chat/CONFIRM)"]
    end

    T1 <-->|"TCP Controle (1-salto)\nUDP Chat Direto + CONFIRM"| T2
    T2 <-->|"TCP Controle (1-salto)\nUDP Chat Direto + CONFIRM"| T3
    T1 <-->|"TCP Controle (1-salto)\nUDP Chat Direto + CONFIRM"| T3
```

### Estrutura de Controle Replicada (Duas Camadas)

Implementada em [`model/EstruturaControle.java`](model/EstruturaControle.java) com métodos `synchronized` e suporte a *deep copy* para serialização segura no *snapshot*:

```text
EstruturaControle (replicada integralmente em cada peer)
├── peersAtivos : Map<nomeNormalizado, MembroInfo(nome, ip, porta)>
├── grupos (ED Primária) : Map<grupoNormalizado, GrupoInfo>
│   ├── "redes2" ──► GrupoInfo (ED Secundária)
│   │                 ├── marlos (10.20.3.36:5001)
│   │                 └── marta  (10.20.3.36:5002)
│   └── "sd"     ──► GrupoInfo (ED Secundária)
│                     ├── marlos (10.20.3.36:5001)
│                     ├── marta  (10.20.3.36:5002)
│                     └── andrei (10.20.3.36:5003)
├── bloqueios : Map<bloqueador, Set<bloqueado>>
└── calcularHashCRC32() : CRC32 canônico ordenado sobre peers, grupos, membros e bloqueios
```

### Fluxo de Entrada (*Bootstrap*), *Deep Snapshot* e Propagação 1-Salto

Para evitar **loops de broadcast**, toda alteração de estado é aplicada localmente pelo peer originador e enviada diretamente em **1 salto TCP** (com ACK booleano síncrono) para cada outro peer conhecido. Quem recebe o evento apenas aplica de forma **idempotente** e **não retransmite**.

```mermaid
sequenceDiagram
    participant C as Novo Peer C (andrei :5003)
    participant A as Peer Bootstrap A (marlos :5001)
    participant B as Peer Existente B (marta :5002)

    C->>A: UDP Broadcast "EDEN_P2P_DISCOVER" (9876..9895)
    A-->>C: UDP Unicast "EDEN_P2P_HERE|marlos|10.20.3.36|5001"

    C->>A: TCP SOLICITAR_ENTRADA (andrei, 10.20.3.36:5003)
    Note over A: Valida nome unico (recusa se duplicado)<br/>Registra C e gera Deep Copy da EstruturaControle
    A-->>C: TCP SNAPSHOT_RESPOSTA [ACEITO + Deep Snapshot]
    Note over C: Instala snapshot localmente<br/>(C ja conhece A e B)

    C->>B: TCP PEER_ENTROU (andrei, 10.20.3.36:5003)
    Note over B: Aplica idempotente (NAO retransmite)
    B-->>C: TCP ACK (true)

    Note over A,C: Todos os 3 peers convergem para o mesmo Hash CRC32
```

### Catálogo Completo do Protocolo (`protocol/TipoMensagem.java`)

| Canal | Tipo (`TipoMensagem`) | Semântica e Comportamento |
| :---: | :--- | :--- |
| **TCP** | `SOLICITAR_ENTRADA` | Novo peer solicita ingresso a qualquer peer conhecido enviando seu `MembroInfo`. |
| **TCP** | `SNAPSHOT_RESPOSTA` | Resposta ao ingresso: `[ACEITO]` com *deep copy* da `EstruturaControle` ou `[RECUSADO]` (ex.: nome duplicado). |
| **TCP** | `PEER_ENTROU` | Anúncio 1-salto do novo peer aos demais nós presentes no snapshot recebido. |
| **TCP** | `CRIAR_GRUPO` | Cria novo grupo e insere o criador como membro (idempotente, 1-salto). |
| **TCP** | `ENTRAR_GRUPO` | Insere o peer em um grupo existente ou recém-criado (idempotente, 1-salto). |
| **TCP** | `SAIR_GRUPO` | Remove o peer de um grupo; se ficar vazio, exclui o grupo automaticamente (1-salto). |
| **TCP** | `BLOQUEAR` / `DESBLOQUEAR` | Propaga restrição/liberação mútua de comunicação entre dois peers (1-salto). |
| **TCP** | `PEER_SAIU` | Saída graciosa (`SAIDA`) ou remoção por queda detectada (`QUEDA`) de todos os grupos e da rede. |
| **TCP** | `PING` / `PONG` | Sonda ativa de disponibilidade disparada após timeout de `CONFIRM` UDP (`1200ms`). |
| **UDP** | `CHAT_GRUPO` | Mensagem de texto (normal ou `VU`) enviada diretamente do remetente para cada membro do grupo. |
| **UDP** | `CHAT_PRIVADO` | Mensagem direta ponto a ponto (`PVT`) para um peer específico. |
| **UDP** | `CONFIRM` | Recibo assíncrono direto ao autor original: `Status 2` (Entregue) e `Status 3` (Lido). |

### Detecção de IP Real na LAN & Tolerância a Falhas

1. **Seleção de Interface Física (`NoP2P.obterIpLocalLAN()`)**: enumera todas as interfaces IPv4 ativas, descarta *loopback* e penaliza/filtra adaptadores virtuais (`docker`, `veth`, `wsl`, `hyper-v`, `vethernet`, `virtualbox`, `vmware`, `vpn`, `tailscale`, `zerotier`), priorizando Wi-Fi e Ethernet reais (ex.: `192.168.x.x`, `10.x.x.x`). Como defesa adicional, durante o *bootstrap* o peer de destino substitui automaticamente eventual IP loopback pelo IP real observado no `Socket.getRemoteSocketAddress()`.
2. **Detecção de Queda Abrupta**:
   - **No envio TCP de controle**: falha de conexão (`IOException`) remove imediatamente o peer inalcançável da estrutura local e propaga `PEER_SAIU(QUEDA)` aos peers vivos.
   - **No envio UDP de chat**: se um destinatário não devolver `CONFIRM Status 2` em `1200ms`, o remetente executa uma sonda TCP `PING`. Caso o `PING` falhe, o peer caído é removido de todos os grupos e `PEER_SAIU(QUEDA)` é propagado, mantendo o `CRC32` idêntico entre todos os sobreviventes.

---

## 📁 Estrutura do Projeto

```text
sd_trabalho04_202310440/
├── Principal.java                   # Ponto de entrada único (`java Principal`) + ShutdownHook
├── CompartilharArquivos.java        # Servidor HTTP leve para compartilhar o projeto na LAN via IP
├── style.css                        # Folha de estilos CSS customizada da interface E.D.E.N.
├── compilar.bat                     # Script de compilação rápida para Windows
├── limpar.bat                       # Script para remover todos os arquivos .class gerados
├── README.md                        # Esta documentação
├── docs/
│   └── screenshots/                 # Capturas reais do sistema em execução (01 a 08)
├── protocol/
│   ├── TipoMensagem.java            # Enum dos 14 tipos de mensagem (TCP controle + UDP chat)
│   └── MensagemP2P.java             # Envelope serializável P2P com factory methods
├── model/
│   ├── MembroInfo.java              # Identidade e endpoint de contato direto (nome, IP, porta)
│   ├── GrupoInfo.java               # ED Secundária: lista idempotente de membros de um grupo
│   ├── EstruturaControle.java       # ED Primária + ED Secundária + Peers + Bloqueios + Hash CRC32
│   ├── NoP2P.java                   # Motor P2P completo (Discovery, Bootstrap, 1-salto, UDP, Queda)
│   └── PeerListener.java            # Interface Observer desacoplando o motor P2P da GUI
├── view/
│   ├── ClienteGUI.java              # Interface gráfica JavaFX completa + Inspetor `◈ Estrutura P2P`
│   ├── TutorialOverlay.java         # Overlay de tutorial interativo guiado (Coach Marks)
│   └── edenIcon.png                 # Ícone da janela e marca d'água temática
└── utils/
    └── LogP2P.java                  # Logger estruturado com cores ANSI por categoria e peer
```

---

## 🚀 Como Compilar e Executar

### Pré-requisitos

- **Java JDK 8 com JavaFX incluído** — recomenda-se [Azul Zulu 8 FX](https://www.azul.com/downloads/?version=java-8-lts&package=jdk-fx) ou [BellSoft Liberica 8 Full](https://bell-sw.com/pages/downloads/#jdk-8-lts).
- Confirme no terminal:
  ```bash
  java -version
  javac -version
  ```

### 1. Compilar o Projeto

**No Windows (script pronto):**
```bat
compilar.bat
```

**Ou via terminal (Windows / Linux / macOS) diretamente na pasta raiz:**
```bash
javac -encoding UTF-8 Principal.java CompartilharArquivos.java utils/*.java protocol/*.java model/*.java view/*.java
```

> Para limpar todos os arquivos `.class` no Windows, execute `limpar.bat`.

### 2. Executar o Sistema (`java Principal`)

Sempre a partir da **pasta raiz do projeto**, execute quantos peers desejar (cada terminal = 1 peer completo):

```bash
java Principal
```

**Opções adicionais de execução:**
- **Informar bootstrap manualmente por argumento** *(opcional — útil em redes onde broadcast UDP é bloqueado)*:
  ```bash
  java Principal 10.20.3.36:5001
  ```
- **Desativar cores ANSI nos logs do terminal** *(opcional)*:
  ```bash
  java -Dcores=false Principal
  ```

### 3. Executando em Rede Real (Múltiplos Computadores na Mesma LAN / Wi-Fi)

1. **Máquina 1 (1º Peer):** rode `java Principal`, informe seu codinome e clique em **Conectar ao Jardim**. O peer iniciará automaticamente com o **IP IPv4 físico da placa Wi-Fi/Ethernet** na porta `5001` (exibido no topo da janela e no terminal).
2. **Máquinas 2, 3, ...:** rode `java Principal`. O **Discovery UDP** localizará automaticamente o 1º peer na rede local.
   - *Se o roteador/firewall da rede corporativa ou universitária filtrar pacotes broadcast UDP*, basta digitar o `IP:Porta` do 1º peer (ex.: `10.20.3.36:5001`) no campo da tela de login e conectar normalmente via TCP/UDP unicast.
3. **Firewall do Windows:** na primeira execução, ao surgir o alerta do Windows Defender Firewall, marque **Redes Privadas** (ou a rede atual) e clique em **Permitir acesso** para liberar o tráfego TCP/UDP das portas `5001+` e `9876+`.

---

## 📡 Compartilhamento de Arquivos na Rede Local (`CompartilharArquivos`)

Para distribuir rapidamente o projeto entre colegas ou máquinas de teste na mesma rede Wi-Fi sem pen drive e sem permissões de administrador, o projeto inclui um servidor HTTP embutido:

```bash
javac -encoding UTF-8 CompartilharArquivos.java
java CompartilharArquivos
```
*(Porta padrão `8080`, ou personalizada via `java CompartilharArquivos 9090`.)*

Ao iniciar, o terminal exibe o endereço IP local acessível por qualquer navegador na mesma rede:
- **`http://<SEU_IP>:8080/`** — página temática do E.D.E.N. listando todos os arquivos individuais para download.
- **`http://<SEU_IP>:8080/eden_p2p.zip`** — gera dinamicamente em memória e baixa o projeto completo pronto para compilar e executar.

---

## 🔍 Observabilidade e Logs em Tempo Real (`LogP2P`)

Cada peer imprime logs estruturados, alinhados por coluna e coloridos por categoria no terminal (`[HH:mm:ss.SSS] [peer @ :porta] [CATEGORIA] mensagem`), permitindo acompanhar cada pacote TCP/UDP, tempo de ACK em milissegundos e a evolução do `CRC32` em tempo real:

| Tag | Significado |
| :--- | :--- |
| `[SISTEMA]` | Abertura/fechamento de sockets TCP/UDP e encerramento gracioso. |
| `[DISCOVERY]` | Sondagens broadcast UDP e respostas de faróis P2P encontrados. |
| `[BOOTSTRAP]` | Validação de nome único, envio/recebimento de *Deep Snapshot* e anúncio `PEER_ENTROU`. |
| `[ESTRUTURA]` | Mutações aplicadas localmente com resumo `peers \| grupos \| CRC32`. |
| `[TCP-TX]` / `[TCP-RX]` | Envio/recebimento de eventos de controle 1-salto com latência e `ACK=OK`. |
| `[UDP-TX]` / `[UDP-RX]` | Mensagens diretas de grupo/privadas/VU com UUID curto e tamanho em bytes. |
| `[CONFIRM]` | Recibos `Status=2 (ENTREGUE)` e `Status=3 (LIDO)` com contagem `k/N`. |
| `[QUEDA]` | Detecção de falha via timeout + TCP `PING` e propagação de `PEER_SAIU(QUEDA)`. |

### Exemplo Real de Saída do Terminal

```text
================================================================================
  INICIANDO PEER E.D.E.N. P2P  |  marlos (10.20.3.36:5001)
================================================================================
[12:47:00.565] [marlos @ :5001    ] [SISTEMA  ] Listener TCP (controle/snapshot) escutando em 0.0.0.0:5001
[12:47:00.566] [marlos @ :5001    ] [SISTEMA  ] Listener UDP (chat direto/CONFIRM) escutando em 0.0.0.0:5001
[12:47:00.566] [marlos @ :5001    ] [BOOTSTRAP] Nenhum peer de bootstrap informado -> iniciando nova rede P2P como 1o peer.
[12:47:00.567] [marlos @ :5001    ] [ESTRUTURA] Estado inicial: peers=1 | grupos=0 | CRC32=0x2DD85A87
[12:47:00.567] [marlos @ :5001    ] [DISCOVERY] Farol UDP P2P ativo na porta 9876

[12:47:05.229] [marlos @ :5001    ] [BOOTSTRAP] SOLICITAR_ENTRADA [ACEITO] para marta (10.20.3.36:5002) -> enviando Deep SNAPSHOT (peers=2 | grupos=0 | CRC32=0x8F20B84C)
[12:47:07.168] [marlos @ :5001    ] [BOOTSTRAP] SOLICITAR_ENTRADA [ACEITO] para andrei (10.20.3.36:5003) -> enviando Deep SNAPSHOT (peers=3 | grupos=0 | CRC32=0xF7073D6D)
[12:47:09.582] [marlos @ :5001    ] [ESTRUTURA] CRIAR_GRUPO 'sd' aplicado localmente -> peers=3 | grupos=2 | CRC32=0x87DA282F
[12:47:09.587] [marlos @ :5001    ] [TCP-TX   ] CRIAR_GRUPO grupo='sd' -> marta (10.20.3.36:5002) | ACK=OK (4ms)
[12:47:09.596] [marlos @ :5001    ] [TCP-TX   ] CRIAR_GRUPO grupo='sd' -> andrei (10.20.3.36:5003) | ACK=OK (8ms)

[12:47:13.949] [marlos @ :5001    ] [UDP-TX   ] CHAT_GRUPO [78a09548] grupo='sd' -> marta (10.20.3.36:5002) (574 bytes)
[12:47:13.951] [marlos @ :5001    ] [UDP-TX   ] CHAT_GRUPO [78a09548] grupo='sd' -> andrei (10.20.3.36:5003) (574 bytes)
[12:47:13.952] [marlos @ :5001    ] [CONFIRM  ] Recebido CONFIRM Status=2 (ENTREGUE) [78a09548] de 'andrei' (2/2)
[12:47:13.960] [marlos @ :5001    ] [CONFIRM  ] Recebido CONFIRM Status=3 (LIDO) [78a09548] de 'marta' (2/2 - TODOS LERAM!)
```

---

## 🧪 Roteiro Completo de Testes (3 Peers)

Use o roteiro abaixo para demonstrar todos os requisitos do trabalho em sala ou laboratório:

| Etapa | Ação Executada | Resultado Esperado |
| :---: | :--- | :--- |
| **1** | Abra 3 terminais na pasta raiz e execute `java Principal` em cada um, entrando como **`marlos`** (Peer A), **`marta`** (Peer B) e **`andrei`** (Peer C). | Peer A inicia nova rede (`:5001`); Peers B (`:5002`) e C (`:5003`) encontram a rede via Discovery UDP, recebem o *Deep Snapshot* e anunciam `PEER_ENTROU`. |
| **2** | *(Validação de unicidade)* Abra uma 4ª janela com `java Principal` e tente conectar com o codinome **`marlos`**. | Entrada recusada com overlay de erro informando que o nome já está em uso na rede. |
| **3** | Em **`marlos`**, clique em **`+ Criar/Entrar`** e crie os grupos `redes2` e `sd`. | Grupos criados localmente e propagados em 1 salto TCP para `marta` e `andrei`. |
| **4** | Em **`marta`** e **`andrei`**, clique em **`Listar Grupos`** e entre no grupo `sd` (tente entrar novamente para testar idempotência). | Membros adicionados sem duplicação; todas as réplicas exibem a mesma estrutura. |
| **5** | Clique em **`◈ Estrutura P2P`** na barra superior dos 3 peers. | Os 3 peers mostram exatamente `[sd] -> marlos, marta, andrei` com seus respectivos `IP:porta` e o **mesmo `Hash CRC32`**. |
| **6** | Em **`marlos`**, envie uma mensagem normal e uma mensagem **`🔒 VU`** no grupo `sd`. | `marta` e `andrei` recebem diretamente via UDP; ticks evoluem `✓` → `✓✓` lima → `✓✓` verde neon ao ler/abrir a VU. |
| **7** | Em **`marta`**, clique em `marlos` na lista **Usuários Online**, envie uma mensagem privada e teste o botão **`⊘ Bloquear`**. | Comunicação direta privada via UDP; enquanto bloqueado, mensagens entre ambos são bloqueadas mutuamente. |
| **8** | Em **`marta`**, selecione o grupo `sd` e clique em **`- Sair`**. | `marta` é removida de `sd` em todos os peers e o `CRC32` converge igualmente nos 3 nós. |
| **9** | **Simule queda abrupta:** finalize o processo de **`andrei`** diretamente pelo Gerenciador de Tarefas (`taskkill /F`) e envie uma nova mensagem em **`marlos`** no grupo `sd`. | Após `1200ms` sem `CONFIRM` UDP, `marlos` executa TCP `PING`, confirma a queda de `andrei`, remove-o da estrutura local e propaga `PEER_SAIU(QUEDA)` para `marta`. |
| **10** | Abra **`◈ Estrutura P2P`** em **`marlos`** e **`marta`**. | `andrei` não consta mais em nenhum grupo nem nos peers ativos, e o **`Hash CRC32`** continua **100% idêntico** em ambos. |

---

## 🎓 Créditos Acadêmicos

- **Autor:** Iury Ramos Sodré (Matrícula: `202310440`)
- **Curso:** Ciência da Computação — CCComp / DCET
- **Instituição:** Universidade Estadual do Sudoeste da Bahia (**UESB**)
- **Disciplina:** Sistemas Distribuídos — Prof. Marlos Marques
- **Ano:** 2026
