# E.D.E.N. P2P — Chat com Grupos Peer-to-Peer Puro (JavaFX)

Sistema distribuído de comunicação instantânea em arquitetura **Peer-to-Peer (P2P) pura** com a interface gráfica completa do **E.D.E.N. (JavaFX)**, sem servidor central e sem nó líder.

- **Autor:** Iury Ramos Sodré (Matrícula: `202310440`)
- **Disciplina:** Sistemas Distribuídos — CCComp / DCET / UESB (Prof. Marlos Marques)
- **Execução:** único comando `java Principal` diretamente na pasta raiz do projeto.
- **Transporte:** Sockets Java puros na mesma porta alocada por peer — **TCP** para controle/snapshot/propagação e **UDP** para mensagens diretas (`SEND`, `PVT`, `VU`) e confirmações (`CONFIRM` ✓ / ✓✓).
- **Estrutura de Controle Replicada:** cada peer mantém uma cópia completa e sincronizada da **ED Primária** (grupos), **ED Secundária** (membros de cada grupo com `nome`, `IP:porta`), peers ativos e bloqueios, inspecionável em tempo real pelo botão **`◈ Estrutura P2P`** na barra superior (com **Hash CRC32**).

---

## 1. Estrutura do Projeto

```text
.
├── Principal.java              # Ponto de entrada único (`java Principal`)
├── style.css                   # Folha de estilos da interface JavaFX
├── protocol/
│   ├── TipoMensagem.java       # Tipos de mensagens TCP (controle) e UDP (chat/CONFIRM)
│   └── MensagemP2P.java        # Envelope serializável P2P
├── model/
│   ├── MembroInfo.java         # Dados de contato direto de cada peer (nome, IP, porta)
│   ├── GrupoInfo.java          # ED Secundária: membros de um grupo
│   ├── EstruturaControle.java  # ED Primária + ED Secundária + Peers + Bloqueios + CRC32
│   ├── NoP2P.java              # Motor P2P (Discovery UDP, Bootstrap TCP, Propagação 1-salto, Chat UDP)
│   └── PeerListener.java       # Observer de eventos P2P para a GUI
├── view/
│   ├── ClienteGUI.java         # Interface gráfica completa JavaFX + Inspetor de Estrutura P2P
│   ├── TutorialOverlay.java    # Tutorial interativo (Coach Marks)
│   └── edenIcon.png            # Ícone e marca d'água do E.D.E.N.
├── compilar.bat                # Compila tudo no Windows
├── limpar.bat / limpar.sh      # Remove todos os arquivos .class
└── README.md
```

---

## 2. Como Compilar e Executar

Pré-requisito: **Java JDK 8 com JavaFX** (ex.: Azul Zulu 8 FX ou BellSoft Liberica 8 Full).

### Compilar
No Windows:
```bat
compilar.bat
```
Ou diretamente no terminal (Windows/Linux/macOS):
```bash
javac -encoding UTF-8 Principal.java protocol/*.java model/*.java view/*.java
```

### Executar (quantos peers quiser, sempre na pasta raiz)
```bash
java Principal
```

- **1º Peer:** abre a janela, digite o codinome (ex.: `marlos`) e clique em **Conectar ao Jardim** → inicia automaticamente a rede P2P (porta `5001`).
- **2º e 3º Peers:** abra outros terminais e rode `java Principal` → o **Discovery UDP automático** localiza a rede P2P sozinho (ou informe `IP:Porta` manualmente se estiver em outra sub-rede), aloca a próxima porta livre (`5002`, `5003`...), valida nome único, baixa o **Snapshot completo** e anuncia `PEER_ENTROU`.

---

## 3. Roteiro de Teste (3 Peers)

1. Abra 3 terminais na pasta raiz e rode `java Principal` em cada um, entrando como **`marlos`** (Peer A), **`marta`** (Peer B) e **`andrei`** (Peer C).
2. *(Opcional)* Tente abrir um 4º `java Principal` com o codinome **`marlos`** → entrada recusada por nome duplicado.
3. Em **`marlos`**, clique em **`+ Criar/Entrar`** e crie o grupo `sd`.
4. Em **`marta`** e **`andrei`**, clique em **`Listar Grupos`** (ou `+ Criar/Entrar`) e entre no grupo `sd`.
5. Clique em **`◈ Estrutura P2P`** na barra superior dos 3 peers e verifique que todos exibem `[sd] -> marlos, marta, andrei` com o **mesmo `Hash CRC32`**.
6. Em **`marlos`**, envie uma mensagem no grupo `sd` (normal ou modo `🔒 VU`) → **`marta`** e **`andrei`** recebem via UDP direto e os ticks evoluem (`✓` → `✓✓` lima → `✓✓` verde neon ao ler).
7. Em **`marta`**, clique em **`- Sair`** no grupo `sd`.
8. Encerre **`andrei`** abruptamente (matando o processo no terminal/gerenciador de tarefas) e envie outra mensagem em **`marlos`** no grupo `sd` → **`marlos`** detecta a queda de `andrei`, remove-o da estrutura local e propaga `PEER_SAIU` para **`marta`**.
9. Clique novamente em **`◈ Estrutura P2P`** em **`marlos`** e **`marta`** e confirme que `andrei` sumiu de ambos e o **`Hash CRC32`** continua idêntico.
