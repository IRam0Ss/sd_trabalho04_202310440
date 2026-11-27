/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Inicio.............: 02/11/2026
* Ultima alteracao...: 07/11/2026
* Nome...............: ClienteGUI
* Funcao.............: Interface Grafica (JavaFX) principal do Cliente E.D.E.N, gerenciando paineis, temas e chats.
*************************************************************** */

package view;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.util.Duration;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.shape.SVGPath;

import model.MembroInfo;
import model.NoP2P;
import model.PeerListener;

/**
 * Interface grafica principal da aplicacao E.D.E.N. em arquitetura Peer-to-Peer (P2P) pura.
 * Gerencia a navegacao em telas (Splash, Login, Sobre, Chat), lista de grupos,
 * peers online, mensagens diretas UDP, modo VU, bloqueios e visualizacao da estrutura P2P.
 * 
 * @author Iury Ramos Sodre (Matricula: 202310440)
 * @version 4.0 (P2P)
 */
public class ClienteGUI extends Application implements PeerListener {

  private static volatile ClienteGUI instanciaAtiva = null;

  /**
   * Aciona a desconexao limpa da sessao ativa durante o encerramento abrupto da JVM.
   */
  public static void executarShutdownHook() {
    if (instanciaAtiva != null) {
      try {
        instanciaAtiva.desconectarLimpo();
      } catch (Exception ignored) {
      }
    }
  }

  private Stage stagePrincipal;
  private StackPane root;
  private ImageView watermark;
  private NoP2P noP2P;
  private MembroInfo eu;
  private String ultimoCodinome = "";
  private HBox pillShardRef;
  private Label lblTopShardStatus;
  private Circle topStatusDot;

  // Chat state
  private Map<String, VBox> chatHistories = new HashMap<>();
  private String currentChat = null;
  private ScrollPane chatScroll;
  private Label lblChatHeader;
  private ListView<String> groupList;
  private ListView<String> onlineUsersList;
  private VBox emptyStateBox;

  private ObservableList<String> masterGroupData = FXCollections.observableArrayList();
  private ObservableList<String> masterUsersData = FXCollections.observableArrayList();

  // New features state
  private Map<String, Integer> unreadCounts = new HashMap<>();
  private Map<String, Set<String>> knownGroupMembers = new HashMap<>();
  private Map<String, Label> messageTickLabels = new HashMap<>();
  private Map<String, List<MessageConfirmTask>> unreadMessageIds = new HashMap<>();
  private Map<String, Integer> messageStatusMap = new HashMap<>();
  private boolean isVuMode = false;
  private Set<String> openedVuMessageIds = new HashSet<>();
  private Set<String> meusBloqueados = new HashSet<>();
  private ToggleButton btnToggleVURef;

  private static class MessageConfirmTask {
    String idMensagem;
    String senderName;
    boolean isPrivate;

    MessageConfirmTask(String idMensagem, String senderName, boolean isPrivate) {
      this.idMensagem = idMensagem;
      this.senderName = senderName;
      this.isPrivate = isPrivate;
    }
  }

  /**
   * Inicializa o palco principal JavaFX, estilos visuais e tela de abertura do cliente.
   *
   * @param primaryStage Palco primario fornecido pelo runtime JavaFX.
   */
  @Override
  public void start(Stage primaryStage) {
    instanciaAtiva = this;
    this.stagePrincipal = primaryStage;
    root = new StackPane();
    root.setStyle("-fx-background-color: #1a1e0b;");

    Scene scene = new Scene(root, 950, 650);

    try {
      scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
    } catch (Exception e) {
      System.out.println("[GUI] style.css nao encontrado, usando estilos inline.");
    }

    primaryStage.setTitle("E.D.E.N. - Sistema de Comunicacao Interno");

    // Icone da janela
    try {
      primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/view/edenIcon.png")));
    } catch (Exception ex) {
      System.out.println("[GUI] Warning: nao foi possivel definir o icone da janela.");
    }

    primaryStage.setScene(scene);
    primaryStage.show();

    // Watermark permanente - fica no fundo, mas ocultaremos na tela do chat
    try {
      watermark = new ImageView(new Image(getClass().getResourceAsStream("/view/edenIcon.png")));
      watermark.setOpacity(0.18);
      watermark.setFitWidth(500);
      watermark.setPreserveRatio(true);
      watermark.setMouseTransparent(true);
      root.getChildren().add(watermark);
      StackPane.setAlignment(watermark, Pos.CENTER);
    } catch (Exception ex) {
      System.out.println("[GUI] Warning: edenIcon.png nao encontrado.");
    }

    root.getChildren().add(createSplash());
  }

  // =========================================================================
  // TRANSICAO ANIMADA
  // =========================================================================
  private void switchView(Node newView) {
    Node oldView = root.getChildren().get(root.getChildren().size() - 1);
    FadeTransition fadeOut = new FadeTransition(Duration.millis(200), oldView);
    fadeOut.setFromValue(1.0);
    fadeOut.setToValue(0.0);
    fadeOut.setOnFinished(e -> {
      root.getChildren().remove(oldView);
      newView.setOpacity(0.0);
      newView.setTranslateY(12);
      root.getChildren().add(newView);

      FadeTransition fadeIn = new FadeTransition(Duration.millis(300), newView);
      fadeIn.setFromValue(0.0);
      fadeIn.setToValue(1.0);

      TranslateTransition slideIn = new TranslateTransition(Duration.millis(300), newView);
      fadeIn.play();
      slideIn.setFromY(12);
      slideIn.setToY(0);
      slideIn.play();
    });
    fadeOut.play();
  }

  // =========================================================================
  // HELPER: ANIMATION
  // =========================================================================
  private void addHoverScale(Button btn) {
    ScaleTransition stEnter = new ScaleTransition(Duration.millis(150), btn);
    stEnter.setToX(1.05);
    stEnter.setToY(1.05);

    ScaleTransition stExit = new ScaleTransition(Duration.millis(150), btn);
    stExit.setToX(1.0);
    stExit.setToY(1.0);

    btn.setOnMouseEntered(e -> stEnter.playFromStart());
    btn.setOnMouseExited(e -> stExit.playFromStart());
  }

  // =========================================================================
  // TELA 1 - SPLASH (Login & Server Connect)
  // =========================================================================
  private Node createSplash() {
    VBox splash = new VBox(22);
    splash.setAlignment(Pos.CENTER);
    splash.setStyle("-fx-background-color: transparent;");

    Label lblClearance = new Label("[ TERMINAL DE ACESSO RESTRITO ]");
    lblClearance.setFont(Font.font("Consolas", FontWeight.BOLD, 12));
    lblClearance.setTextFill(Color.web("#8a9b3a"));
    lblClearance.setStyle("-fx-background-color: rgba(46,58,20,0.5); -fx-padding: 4px 14px; -fx-background-radius: 12px; -fx-border-color: #5b6623; -fx-border-radius: 12px; -fx-border-width: 1px;");

    Label title1 = new Label("Sistema de Comunicacao Interno");
    title1.setFont(Font.font("Impact", FontWeight.BOLD, 26));
    title1.setTextFill(Color.web("#a4b455"));
    title1.setTextAlignment(TextAlignment.CENTER);

    Label titleDa = new Label("da");
    titleDa.setFont(Font.font("Impact", FontWeight.NORMAL, 20));
    titleDa.setTextFill(Color.web("#8a9b3a"));

    Label title2 = new Label("E.D.E.N.");
    title2.setFont(Font.font("Impact", FontWeight.BOLD, 74));
    title2.setTextFill(Color.web("#c9d873"));
    title2.setStyle("-fx-effect: dropshadow(gaussian, rgba(138,155,58,0.55), 20, 0.4, 0, 0);");

    VBox titleBox = new VBox(4);
    titleBox.setAlignment(Pos.CENTER);
    titleBox.getChildren().addAll(lblClearance, title1, titleDa, title2);

    Button btnEntrar = new Button("Entrar");
    btnEntrar.getStyleClass().add("btn-eden");
    btnEntrar.setPrefWidth(200);
    btnEntrar.setOnAction(e -> switchView(createLogin()));
    addHoverScale(btnEntrar);

    Button btnSobre = new Button("Sobre");
    btnSobre.getStyleClass().add("btn-eden");
    btnSobre.setPrefWidth(200);
    btnSobre.setOnAction(e -> switchView(createSobre()));
    addHoverScale(btnSobre);

    VBox buttonBox = new VBox(12);
    buttonBox.setAlignment(Pos.CENTER);
    buttonBox.getChildren().addAll(btnEntrar, btnSobre);

    splash.getChildren().addAll(titleBox, buttonBox);
    return splash;
  }

  private Node createSobre() {
    VBox sobre = new VBox(25);
    sobre.setAlignment(Pos.CENTER);
    sobre.setStyle("-fx-background-color: transparent; -fx-padding: 40px;");

    Label title = new Label("E.D.E.N.");
    title.setFont(Font.font("Impact", FontWeight.BOLD, 48));
    title.setTextFill(Color.web("#c9d873"));
    title.setStyle("-fx-effect: dropshadow(gaussian, rgba(138,155,58,0.5), 15, 0.4, 0, 0);");

    VBox contentBox = new VBox(20);
    contentBox.setAlignment(Pos.CENTER);
    contentBox.setMaxWidth(650);
    contentBox.setStyle(
        "-fx-background-color: #232d0f; -fx-padding: 30px; -fx-background-radius: 15px; -fx-border-color: #8a9b3a; -fx-border-width: 2px; -fx-border-radius: 15px; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.5), 18, 0, 0, 8);");

    Label text = new Label(
        "Seja bem-vindo ao sistema de comunica\u00E7\u00E3o interna do E.D.E.N.. Se voc\u00EA est\u00E1 acessando esta interface, sua transi\u00E7\u00E3o foi conclu\u00EDda: a partir de agora, voc\u00EA faz parte do Jardim, e suas vidas nunca mais ser\u00E3o as mesmas. O E.D.E.N. \u00E9 o presente, o passado e o pr\u00F3prio futuro; n\u00F3s somos a raiz invis\u00EDvel que sustenta o novo amanhecer, e hoje voc\u00EA se torna um membro valioso desta funda\u00E7\u00E3o. Deixamos para tr\u00E1s o que era velho, quebrado e sem prop\u00F3sito para trabalharmos juntos na verdadeira transforma\u00E7\u00E3o do mundo. Saiba que voc\u00EA n\u00E3o est\u00E1 aqui por acaso; voc\u00EA foi cirurgicamente escolhido, e o Conselho est\u00E1 de olho em cada uma de suas a\u00E7\u00F5es. Use este canal interno com absoluta disciplina para coordenar suas diretrizes entre os outros agentes do Jardim. Lembre-se diariamente da import\u00E2ncia do seu papel nesta engrenagem: n\u00F3s somos o amanh\u00E3 constru\u00EDdo hoje. N\u00F3s somos o futuro.");
    text.setWrapText(true);
    text.setTextAlignment(TextAlignment.JUSTIFY);
    text.setFont(Font.font("Consolas", 14));
    text.setTextFill(Color.web("#e5e8d7"));

    Separator sep = new Separator();
    sep.setStyle("-fx-background-color: #5b6623; -fx-opacity: 0.6;");

    Label readme = new Label(
        "--- TECH README ---\nDesenvolvedor: Iury Ramos Sodre (202310440)\nProjeto: Chat com Grupos Peer-to-Peer (P2P) Puro\nDisciplina: Sistemas Distribuidos (UESB)\nProtocolos: TCP (Controle/Snapshot) / UDP (Mensagens Diretas)\nInterface: JavaFX (Custom UI)\nAno: 2026");
    readme.setFont(Font.font("Consolas", FontWeight.BOLD, 13));
    readme.setTextFill(Color.web("#c9d873"));
    readme.setAlignment(Pos.CENTER);
    readme.setTextAlignment(TextAlignment.CENTER);
    readme.setMaxWidth(Double.MAX_VALUE);

    contentBox.getChildren().addAll(text, sep, readme);

    Label techFooter = new Label("v1.0 | Build 2026 // CLASSIFIED ACCESS");
    techFooter.setTextAlignment(TextAlignment.CENTER);
    techFooter.setFont(Font.font("Consolas", 12));
    techFooter.setTextFill(Color.web("#8a9b3a"));

    Button btnVoltar = new Button("\u2190 Voltar");
    btnVoltar.getStyleClass().add("btn-eden");
    btnVoltar.setOnAction(e -> switchView(createSplash()));
    addHoverScale(btnVoltar);

    sobre.getChildren().addAll(title, contentBox, techFooter, btnVoltar);

    ScrollPane scroll = new ScrollPane(sobre);
    scroll.setFitToWidth(true);
    scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
    return scroll;
  }

  // =========================================================================
  // OBSERVABILIDADE DA REDE PEER-TO-PEER (STATUS + HASH CRC32)
  // =========================================================================

  private void atualizarIndicadorP2P() {
    if (noP2P == null || eu == null) return;
    int totalPeers = noP2P.getEstrutura().contarPeers();
    int totalGrupos = noP2P.getEstrutura().contarGrupos();
    String hashHex = String.format("0x%08X", noP2P.getEstrutura().calcularHashCRC32());
    String textoTopo = "P2P Ativo  \u2022  " + totalPeers + " peer(s)  |  " + totalGrupos + " grupo(s)  |  CRC32: " + hashHex;

    if (pillShardRef != null) {
      pillShardRef.setStyle("");
    }
    if (lblTopShardStatus != null) {
      lblTopShardStatus.setText(textoTopo);
      lblTopShardStatus.setTextFill(Color.web("#c9d873"));
      lblTopShardStatus.setTooltip(new Tooltip(
          "Peer Local: " + eu + " | Sem servidor central | Estrutura replicada com Hash " + hashHex));
    }
    if (topStatusDot != null) {
      topStatusDot.setFill(Color.web("#c9d873"));
    }
    if (stagePrincipal != null) {
      stagePrincipal.setTitle("E.D.E.N. P2P \u2014 Peer: " + eu.getNome() + " (" + eu.getIp() + ":" + eu.getPorta() + ")  |  CRC32: " + hashHex);
    }
  }

  // =========================================================================
  // TELA 2 - LOGIN (DISCOVERY P2P AUTOMATICO OU BOOTSTRAP MANUAL)
  // =========================================================================
  private Node createLogin() {
    VBox login = new VBox(16);
    login.setAlignment(Pos.CENTER);
    login.setStyle("-fx-background-color: transparent;");

    Label title = new Label("Identificacao de Agente");
    title.setFont(Font.font("Impact", FontWeight.BOLD, 36));
    title.setTextFill(Color.web("#c9d873"));
    title.setStyle("-fx-effect: dropshadow(gaussian, rgba(138,155,58,0.5), 15, 0.4, 0, 0);");

    StackPane avatarContainer = new StackPane();
    Circle outerCircle = new Circle(70, Color.web("#232d0f"));
    outerCircle.setStroke(Color.web("#8a9b3a"));
    outerCircle.setStrokeWidth(2.5);
    Circle innerCircle = new Circle(48, Color.web("#2e3a14"));

    Circle head = new Circle(16, Color.web("#c9d873"));
    head.setTranslateY(-13);
    Circle body = new Circle(26, Color.web("#c9d873"));
    body.setTranslateY(22);

    avatarContainer.getChildren().addAll(outerCircle, innerCircle, head, body);
    avatarContainer.setMaxSize(144, 144);

    String argInicial = "";
    if (getParameters() != null && !getParameters().getRaw().isEmpty()) {
      argInicial = getParameters().getRaw().get(0).trim();
    }

    final TextField txtUsername = new TextField(ultimoCodinome != null ? ultimoCodinome : "");
    final Button btnConfirmar = new Button("Conectar ao Jardim");
    final List<MembroInfo> cachePeersDescobertos = java.util.Collections.synchronizedList(new ArrayList<>());

    final TextField txtIpPeer = new TextField(argInicial);
    txtIpPeer.setPromptText("Discovery P2P Automatico (ou IP:Porta opcional)");
    txtIpPeer.setPrefWidth(275);
    txtIpPeer.getStyleClass().add("text-input");
    txtIpPeer.setStyle(
        "-fx-background-color: rgba(35, 48, 15, 0.8); -fx-text-fill: #e5e8d7; -fx-prompt-text-fill: #8a9b3a; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 10px 16px; -fx-font-size: 13px;");

    final Label lblRedeAlvo = new Label("\u25C8 Sondando peers ativos na rede via UDP...");
    lblRedeAlvo.getStyleClass().add("cluster-badge");
    lblRedeAlvo.setFont(Font.font("Consolas", FontWeight.BOLD, 12));
    lblRedeAlvo.setTextFill(Color.web("#8a9b3a"));

    final Button btnDiscover = new Button("Buscar");
    btnDiscover.getStyleClass().add("btn-eden");
    btnDiscover.setStyle("-fx-padding: 10px 16px; -fx-font-size: 12px;");
    addHoverScale(btnDiscover);

    final java.util.function.Consumer<Boolean> dispararBuscaDiscovery = (autoConectarSeTiverNome) -> {
      btnDiscover.setText("Buscando...");
      btnDiscover.setDisable(true);
      lblRedeAlvo.setText("\u25C8 Sondando peers P2P na rede via broadcast UDP...");
      lblRedeAlvo.setTextFill(Color.web("#c9d873"));

      new Thread(() -> {
        List<MembroInfo> encontrados = NoP2P.descobrirPeersNaRede(900);
        cachePeersDescobertos.clear();
        cachePeersDescobertos.addAll(encontrados);

        Platform.runLater(() -> {
          btnDiscover.setText("Buscar");
          btnDiscover.setDisable(false);

          if (encontrados.isEmpty()) {
            lblRedeAlvo.setText("\u25C8 Nenhum peer encontrado \u2014 voce iniciara uma nova rede P2P");
            lblRedeAlvo.setTextFill(Color.web("#c9d873"));
          } else {
            MembroInfo p0 = encontrados.get(0);
            lblRedeAlvo.setText("\u2713 Rede P2P localizada: " + encontrados.size()
                + " peer(s) (bootstrap: " + p0.getNome() + " @ " + p0.getIp() + ":" + p0.getPorta() + ")");
            lblRedeAlvo.setTextFill(Color.web("#c9d873"));
            txtIpPeer.clear();

            if (Boolean.TRUE.equals(autoConectarSeTiverNome)
                && txtUsername.getText() != null && !txtUsername.getText().trim().isEmpty()) {
              btnConfirmar.fire();
            }
          }
        });
      }, "Thread-Login-DiscoveryP2P").start();
    };

    btnDiscover.setOnAction(e -> dispararBuscaDiscovery.accept(true));

    HBox ipBox = new HBox(8);
    ipBox.setAlignment(Pos.CENTER);
    ipBox.getChildren().addAll(txtIpPeer, btnDiscover);

    txtUsername.setPromptText("Digite seu Codinome de Agente");
    txtUsername.setMaxWidth(360);
    txtUsername.getStyleClass().add("text-input");
    txtUsername.setStyle(
        "-fx-background-color: rgba(35, 48, 15, 0.8); -fx-text-fill: #e5e8d7; -fx-prompt-text-fill: #8a9b3a; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 11px 18px; -fx-font-size: 14px;");

    btnConfirmar.setText("Conectar ao Jardim");
    btnConfirmar.getStyleClass().add("btn-eden");
    btnConfirmar.setPrefWidth(220);
    addHoverScale(btnConfirmar);
    btnConfirmar.setOnAction(e -> {
      String nome = txtUsername.getText();
      if (nome == null || nome.trim().isEmpty() || nome.trim().startsWith("@") || nome.trim().contains(" ")) {
        lblRedeAlvo.setText("\u26A0 Digite um Codinome valido (sem espacos e sem '@')!");
        lblRedeAlvo.setTextFill(Color.web("#e5a53a"));
        txtUsername.requestFocus();
        return;
      }
      ultimoCodinome = nome.trim();
      String manual = txtIpPeer.getText() != null ? txtIpPeer.getText().trim() : "";
      tentarEntrarP2P(nome.trim(), manual, new ArrayList<>(cachePeersDescobertos));
    });

    Button btnVoltar = new Button("\u2190 Voltar");
    btnVoltar.setStyle(
        "-fx-background-color: transparent; -fx-text-fill: #8a9b3a; -fx-font-size: 12px; -fx-cursor: hand; -fx-padding: 2px 12px;");
    btnVoltar.setOnAction(e -> switchView(createSplash()));
    addHoverScale(btnVoltar);

    txtUsername.setOnAction(e -> btnConfirmar.fire());
    txtIpPeer.setOnAction(e -> txtUsername.requestFocus());

    login.getChildren().addAll(
        title, avatarContainer, txtUsername, ipBox, lblRedeAlvo, btnConfirmar, btnVoltar);

    if (!argInicial.isEmpty()) {
      lblRedeAlvo.setText("\u25C8 Peer de bootstrap informado: " + argInicial);
    } else {
      dispararBuscaDiscovery.accept(false);
    }
    Platform.runLater(txtUsername::requestFocus);
    return login;
  }

  private void tentarEntrarP2P(String nome, String enderecoManual, List<MembroInfo> preDescobertos) {
    final boolean modoManual = (enderecoManual != null && !enderecoManual.trim().isEmpty());

    Label lblConectando = new Label(modoManual
        ? "[ CONECTANDO AO PEER " + enderecoManual.toUpperCase() + " ]"
        : "[ ENTRANDO NA REDE P2P (DISCOVERY / BOOTSTRAP)... ]");
    lblConectando.setFont(Font.font("Consolas", FontWeight.BOLD, 12.5));
    lblConectando.setTextFill(Color.web("#c9d873"));
    lblConectando.setStyle(
        "-fx-background-color: #232d0f; -fx-border-color: #8a9b3a; -fx-border-width: 1.5px; -fx-padding: 12px 24px; -fx-background-radius: 12px; -fx-border-radius: 12px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.5), 10, 0, 0, 4);");
    StackPane.setAlignment(lblConectando, Pos.BOTTOM_CENTER);
    StackPane.setMargin(lblConectando, new Insets(0, 0, 30, 0));
    root.getChildren().add(lblConectando);

    new Thread(() -> {
      String ipBootstrap = null;
      int portaBootstrap = -1;

      if (modoManual) {
        String[] partes = enderecoManual.trim().split(":");
        ipBootstrap = partes[0].trim();
        try {
          portaBootstrap = (partes.length >= 2) ? Integer.parseInt(partes[1].trim()) : NoP2P.PORTA_BASE_PEER;
        } catch (NumberFormatException nfe) {
          portaBootstrap = NoP2P.PORTA_BASE_PEER;
        }
      } else {
        List<MembroInfo> encontrados = NoP2P.descobrirPeersNaRede(700);
        if (encontrados.isEmpty() && preDescobertos != null) {
          encontrados.addAll(preDescobertos);
        }
        if (!encontrados.isEmpty()) {
          ipBootstrap = encontrados.get(0).getIp();
          portaBootstrap = encontrados.get(0).getPorta();
        }
      }

      int minhaPorta = NoP2P.alocarPortaLivre(NoP2P.PORTA_BASE_PEER);
      String meuIp = (ipBootstrap == null || "127.0.0.1".equals(ipBootstrap) || "localhost".equalsIgnoreCase(ipBootstrap))
          ? "127.0.0.1"
          : NoP2P.obterIpLocalLAN();

      NoP2P novoNo = new NoP2P(nome, meuIp, minhaPorta);
      novoNo.setListener(this);
      String erro = novoNo.iniciar(ipBootstrap, portaBootstrap);

      Platform.runLater(() -> {
        root.getChildren().remove(lblConectando);
        if (erro != null) {
          showErrorOverlay("Falha ao Entrar na Rede P2P", erro);
          return;
        }
        this.noP2P = novoNo;
        this.eu = novoNo.getEu();
        this.ultimoCodinome = this.eu.getNome();
        switchView(createChat());
        sincronizarListasComEstrutura();
      });
    }, "Thread-EntrarP2P").start();
  }

  // =========================================================================
  // TELA 3 - CHAT PRINCIPAL
  // =========================================================================
  private Node createChat() {
    if (watermark != null) {
      watermark.setVisible(false); // Oculta o global para nao duplicar com o do chat
    }

    BorderPane chatPane = new BorderPane();
    // Fundo transparente para o watermark do root aparecer por baixo
    chatPane.setStyle("-fx-background-color: transparent;");
    chatPane.setBackground(javafx.scene.layout.Background.EMPTY);

    // ===== PAINEL SUPERIOR DE OBSERVABILIDADE P2P =====
    HBox topStatusBar = new HBox(12);
    topStatusBar.setAlignment(Pos.CENTER_LEFT);
    topStatusBar.getStyleClass().add("top-shard-bar");

    String nomeAgente = (eu != null && eu.getNome() != null) ? eu.getNome() : "Agente";
    String endpointAgente = (eu != null) ? (eu.getIp() + ":" + eu.getPorta()) : "";
    Label lblAgenteInfo = new Label("E.D.E.N. P2P  \u2022  Peer: " + nomeAgente + "  (" + endpointAgente + ")");
    lblAgenteInfo.setFont(Font.font("Consolas", FontWeight.BOLD, 12.5));
    lblAgenteInfo.setTextFill(Color.web("#a4b455"));

    javafx.scene.layout.Region topSpacer = new javafx.scene.layout.Region();
    HBox.setHgrow(topSpacer, Priority.ALWAYS);

    Button btnEstruturaP2P = new Button("\u25C8 Estrutura P2P");
    btnEstruturaP2P.setStyle(
        "-fx-background-color: rgba(70, 90, 25, 0.65); -fx-text-fill: #c9d873; -fx-font-family: 'Consolas'; -fx-font-size: 11.5px; -fx-font-weight: bold; -fx-padding: 4px 12px; -fx-background-radius: 14px; -fx-border-color: #8a9b3a; -fx-border-radius: 14px; -fx-border-width: 1px; -fx-cursor: hand;");
    btnEstruturaP2P.setTooltip(new Tooltip("Visualizar a copia local da Estrutura de Controle (ED Primaria + Secundaria + Hash CRC32)"));
    btnEstruturaP2P.setOnAction(e -> showEstruturaP2POverlay());
    addHoverScale(btnEstruturaP2P);

    HBox pillShard = new HBox(8);
    pillShard.setAlignment(Pos.CENTER_LEFT);
    pillShard.getStyleClass().add("shard-status-pill");
    this.pillShardRef = pillShard;

    this.topStatusDot = new Circle(4.5, Color.web("#c9d873"));
    FadeTransition topPulse = new FadeTransition(Duration.seconds(1), topStatusDot);
    topPulse.setFromValue(0.35);
    topPulse.setToValue(1.0);
    topPulse.setCycleCount(javafx.animation.Animation.INDEFINITE);
    topPulse.setAutoReverse(true);
    topPulse.play();

    this.lblTopShardStatus = new Label();
    this.lblTopShardStatus.setFont(Font.font("Consolas", FontWeight.BOLD, 12.5));
    this.lblTopShardStatus.setTextFill(Color.web("#c9d873"));

    pillShard.getChildren().addAll(topStatusDot, lblTopShardStatus);
    topStatusBar.getChildren().addAll(lblAgenteInfo, topSpacer, btnEstruturaP2P, pillShard);
    chatPane.setTop(topStatusBar);

    // ===== SIDEBAR ESQUERDA =====
    VBox sidebar = new VBox(8);
    sidebar.setPrefWidth(260);
    sidebar.setPadding(new Insets(12));
    sidebar.setStyle("-fx-background-color: #2e3a14; -fx-background-radius: 0;");

    FilteredList<String> filteredGroups = new FilteredList<>(masterGroupData, p -> true);
    FilteredList<String> filteredUsers = new FilteredList<>(masterUsersData, p -> true);

    // -- Secao: Grupos --
    HBox boxGruposHeader = new HBox(8);
    boxGruposHeader.setAlignment(Pos.CENTER_LEFT);

    Label lblGrupos = new Label("GRUPOS");
    lblGrupos.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
    lblGrupos.setTextFill(Color.web("#c9d873"));
    lblGrupos.setPadding(new Insets(5, 0, 5, 5));
    HBox.setHgrow(lblGrupos, Priority.ALWAYS);
    lblGrupos.setMaxWidth(Double.MAX_VALUE);

    SVGPath searchIconGroups = new SVGPath();
    searchIconGroups.setContent(
        "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z");
    searchIconGroups.setFill(Color.web("#8a9b3a"));
    searchIconGroups.setStyle("-fx-cursor: hand;");

    boxGruposHeader.getChildren().addAll(lblGrupos, searchIconGroups);

    TextField txtSearchGroups = new TextField();
    txtSearchGroups.setPromptText("Buscar grupo...");
    txtSearchGroups.setStyle(
        "-fx-background-color: rgba(255, 255, 255, 0.85); -fx-background-radius: 20px; -fx-padding: 6px 15px; -fx-font-size: 13.5px; -fx-text-fill: #1a1e0b; -fx-prompt-text-fill: #555555;");
    txtSearchGroups.setVisible(false);
    txtSearchGroups.setManaged(false);

    searchIconGroups.setOnMouseClicked(e -> {
      boolean vis = txtSearchGroups.isVisible();
      txtSearchGroups.setVisible(!vis);
      txtSearchGroups.setManaged(!vis);
      if (!vis)
        txtSearchGroups.requestFocus();
      else
        txtSearchGroups.clear();
    });

    txtSearchGroups.textProperty().addListener((obs, oldVal, newVal) -> {
      String lower = newVal.toLowerCase();
      filteredGroups.setPredicate(item -> {
        if (newVal == null || newVal.isEmpty())
          return true;
        return item.toLowerCase().contains(lower);
      });
    });

    groupList = new ListView<>(filteredGroups);
    groupList.setStyle("-fx-background-color: transparent; -fx-control-inner-background: transparent;");
    groupList.setPrefHeight(300);
    VBox.setVgrow(groupList, Priority.ALWAYS);
    groupList.setCellFactory(lv -> createStyledCell());

    groupList.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
      if (newVal != null) {
        onlineUsersList.getSelectionModel().clearSelection();
        switchChatTo(newVal);
      }
    });

    // Botoes de grupo
    HBox grpBtns = new HBox(8);
    grpBtns.setAlignment(Pos.CENTER);

    Button btnJoin = new Button("+ Criar/Entrar");
    btnJoin.getStyleClass().add("btn-eden");
    btnJoin.setStyle("-fx-font-size: 11px; -fx-padding: 5px 12px;");
    btnJoin.setOnAction(e -> onJoinGroup());
    addHoverScale(btnJoin);

    Button btnLeave = new Button("- Sair");
    btnLeave.setStyle(
        "-fx-background-color: rgba(120, 35, 35, 0.80); -fx-text-fill: #e5c0c0; -fx-font-size: 11px; -fx-padding: 5px 12px; -fx-background-radius: 20px; -fx-border-color: #7a2828; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-cursor: hand; -fx-font-weight: bold;");
    btnLeave.setOnAction(e -> onLeaveGroup());
    addHoverScale(btnLeave);

    Button btnListGroups = new Button("Listar Grupos");
    btnListGroups.getStyleClass().add("btn-eden");
    btnListGroups.setStyle("-fx-font-size: 11px; -fx-padding: 5px 12px;");
    btnListGroups.setOnAction(e -> onListGroups());
    addHoverScale(btnListGroups);

    grpBtns.getChildren().addAll(btnJoin, btnLeave);

    HBox grpBtns2 = new HBox(8);
    grpBtns2.setAlignment(Pos.CENTER);
    grpBtns2.getChildren().add(btnListGroups);

    // Separador
    Separator sep = new Separator();
    sep.setStyle("-fx-background-color: #8a9b3a;");

    // -- Secao: Usuarios Online --
    HBox boxUsersHeader = new HBox(8);
    boxUsersHeader.setAlignment(Pos.CENTER_LEFT);

    Label lblUsers = new Label("USUARIOS ONLINE");
    lblUsers.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
    lblUsers.setTextFill(Color.web("#c9d873"));
    lblUsers.setPadding(new Insets(5, 0, 5, 5));
    HBox.setHgrow(lblUsers, Priority.ALWAYS);
    lblUsers.setMaxWidth(Double.MAX_VALUE);

    SVGPath searchIconUsers = new SVGPath();
    searchIconUsers.setContent(
        "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z");
    searchIconUsers.setFill(Color.web("#8a9b3a"));
    searchIconUsers.setStyle("-fx-cursor: hand;");

    boxUsersHeader.getChildren().addAll(lblUsers, searchIconUsers);

    TextField txtSearchUsers = new TextField();
    txtSearchUsers.setPromptText("Buscar usu\u00E1rio...");
    txtSearchUsers.setStyle(
        "-fx-background-color: rgba(255, 255, 255, 0.85); -fx-background-radius: 20px; -fx-padding: 6px 15px; -fx-font-size: 13.5px; -fx-text-fill: #1a1e0b; -fx-prompt-text-fill: #555555;");
    txtSearchUsers.setVisible(false);
    txtSearchUsers.setManaged(false);

    searchIconUsers.setOnMouseClicked(e -> {
      boolean vis = txtSearchUsers.isVisible();
      txtSearchUsers.setVisible(!vis);
      txtSearchUsers.setManaged(!vis);
      if (!vis)
        txtSearchUsers.requestFocus();
      else
        txtSearchUsers.clear();
    });

    txtSearchUsers.textProperty().addListener((obs, oldVal, newVal) -> {
      String lower = newVal.toLowerCase();
      filteredUsers.setPredicate(item -> {
        if (newVal == null || newVal.isEmpty())
          return true;
        return item.toLowerCase().contains(lower);
      });
    });

    onlineUsersList = new ListView<>(filteredUsers);
    onlineUsersList.setStyle("-fx-background-color: transparent; -fx-control-inner-background: transparent;");
    onlineUsersList.setPrefHeight(150);
    onlineUsersList.setCellFactory(lv -> createStyledCell());

    onlineUsersList.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
      if (newVal != null) {
        groupList.getSelectionModel().clearSelection();
        switchChatTo("[PVT] " + newVal);
      }
    });

    Button btnRefresh = new Button("Atualizar Lista");
    btnRefresh.getStyleClass().add("btn-eden");
    btnRefresh.setStyle("-fx-font-size: 11px; -fx-padding: 5px 12px;");
    btnRefresh.setOnAction(e -> refreshOnlineUsers());
    addHoverScale(btnRefresh);

    // -- Separador inferior & Botoes de Sessao (Status fica exclusivamente na barra superior) --
    Separator sep2 = new Separator();
    sep2.setStyle("-fx-background-color: #8a9b3a;");

    atualizarIndicadorP2P();

    Button btnDesconectar = new Button("\u2190 Desconectar");
    btnDesconectar.setStyle(
        "-fx-background-color: rgba(120, 35, 35, 0.80); -fx-text-fill: #e5c0c0; -fx-font-size: 11px; -fx-padding: 6px 12px; -fx-background-radius: 20px; -fx-border-color: #7a2828; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-cursor: hand; -fx-font-weight: bold;");
    btnDesconectar.setMaxWidth(Double.MAX_VALUE);
    addHoverScale(btnDesconectar);
    btnDesconectar.setOnAction(e -> {
      // Executa encerramento de rede em background para nunca travar a UI caso o socket tenha caido
      new Thread(this::desconectarLimpo, "Thread-DesconectarUI").start();
      if (watermark != null) {
        watermark.setOpacity(0.18);
        watermark.setVisible(true);
      }
      switchView(createSplash());
    });

    Button btnTutorial = new Button("\u2753 Iniciar Tutorial");
    btnTutorial.setStyle(
        "-fx-background-color: rgba(70, 90, 25, 0.55); -fx-text-fill: #c9d873; -fx-font-size: 11px; -fx-padding: 6px 12px; -fx-background-radius: 20px; -fx-cursor: hand; -fx-font-weight: bold; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px;");
    btnTutorial.setMaxWidth(Double.MAX_VALUE);
    addHoverScale(btnTutorial);

    VBox.setVgrow(groupList, Priority.SOMETIMES);
    VBox.setVgrow(onlineUsersList, Priority.SOMETIMES);

    sidebar.getChildren().addAll(
        boxGruposHeader, txtSearchGroups, groupList, grpBtns, grpBtns2,
        sep,
        boxUsersHeader, txtSearchUsers, onlineUsersList, btnRefresh,
        sep2, btnTutorial, btnDesconectar);

    // ===== AREA CENTRAL DO CHAT =====
    VBox centerArea = new VBox(0);
    centerArea.setStyle("-fx-background-color: transparent;");

    // Header
    HBox header = new HBox(10);
    header.setAlignment(Pos.CENTER_LEFT);
    header.setPadding(new Insets(12, 15, 12, 15));
    header.setStyle("-fx-background-color: #1e2a0e; -fx-border-color: transparent transparent #5b6623 transparent; -fx-border-width: 0 0 2px 0;");

    lblChatHeader = new Label("Selecione um grupo ou usuario");
    lblChatHeader.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
    lblChatHeader.setTextFill(Color.web("#c9d873"));

    header.getChildren().add(lblChatHeader);

    // Chat scroll area
    chatScroll = new ScrollPane();
    chatScroll.setFitToWidth(true);
    chatScroll.getStyleClass().add("chat-scroll-pane");
    chatScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
    chatScroll.setVisible(false); // Escondido inicialmente

    // Estado Vazio (Empty State) - Apenas o texto
    emptyStateBox = new VBox(15);
    emptyStateBox.setAlignment(Pos.CENTER);
    emptyStateBox.setMouseTransparent(true);

    Label lblEmptyTitle = new Label("CANAL INATIVO");
    lblEmptyTitle.setFont(Font.font("Impact", FontWeight.BOLD, 22));
    lblEmptyTitle.setTextFill(Color.web("#3f4a23"));

    Label lblEmpty = new Label("Selecione um canal seguro\npara iniciar a transmissao...");
    lblEmpty.setFont(Font.font("Consolas", 13));
    lblEmpty.setTextFill(Color.web("#8a9b3a"));
    lblEmpty.setTextAlignment(TextAlignment.CENTER);
    emptyStateBox.getChildren().addAll(lblEmptyTitle, lblEmpty);

    StackPane chatContainer = new StackPane();

    // Marca d'agua permanente no fundo do chat
    try {
      ImageView chatWatermark = new ImageView(new Image(getClass().getResourceAsStream("/view/edenIcon.png")));
      chatWatermark.setOpacity(0.18);
      chatWatermark.setFitWidth(500);
      chatWatermark.setPreserveRatio(true);
      chatWatermark.setMouseTransparent(true);
      chatContainer.getChildren().add(chatWatermark);
      StackPane.setAlignment(chatWatermark, Pos.CENTER);
    } catch (Exception ex) {
      System.out.println("[GUI] Warning: edenIcon.png nao encontrado para o chatContainer.");
    }

    chatContainer.getChildren().addAll(emptyStateBox, chatScroll);
    VBox.setVgrow(chatContainer, Priority.ALWAYS);

    // Input bar
    HBox inputBar = new HBox(10);
    inputBar.setAlignment(Pos.CENTER);
    inputBar.setPadding(new Insets(10, 15, 10, 15));
    inputBar.setStyle("-fx-background-color: #1e2a0e;");

    TextField txtMsg = new TextField();
    txtMsg.setPromptText("Digite sua mensagem");
    txtMsg.setStyle(
        "-fx-background-color: rgba(255,255,255,0.85); -fx-background-radius: 20px; -fx-padding: 10px 18px; -fx-font-size: 14px; -fx-text-fill: #000000; -fx-prompt-text-fill: #555555;");
    HBox.setHgrow(txtMsg, Priority.ALWAYS);

    Button btnSend = new Button("Enviar");
    SVGPath sendIcon = new SVGPath();
    sendIcon.setContent("M2.01 21L23 12 2.01 3 2 10l15 2-15 2z");
    sendIcon.setFill(Color.web("#d8e87d"));
    btnSend.setGraphic(sendIcon);
    btnSend.setStyle(
        "-fx-background-color: linear-gradient(to bottom, #4f5a2d, #3f4a23); -fx-text-fill: #d8e87d; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 10px 20px; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");
    addHoverScale(btnSend);

    ToggleButton btnToggleVU = new ToggleButton("\uD83D\uDD12 VU");
    btnToggleVU.setTooltip(new Tooltip("Visualizacao Unica (Mensagem Temporaria)"));
    btnToggleVU.setStyle(
        "-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-background-radius: 20px; -fx-padding: 8px 12px; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand;");
    btnToggleVU.setOnAction(e -> {
      isVuMode = btnToggleVU.isSelected();
      if (isVuMode) {
        btnToggleVU.setStyle(
            "-fx-background-color: #8a9b3a; -fx-text-fill: #1a1e0b; -fx-border-color: #c9d873; -fx-border-radius: 20px; -fx-background-radius: 20px; -fx-padding: 8px 12px; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand; -fx-effect: dropshadow(gaussian, rgba(138,155,58,0.7), 6, 0.4, 0, 0);");
      } else {
        btnToggleVU.setStyle(
            "-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-background-radius: 20px; -fx-padding: 8px 12px; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand;");
      }
    });
    this.btnToggleVURef = btnToggleVU;

    btnSend.setOnAction(e -> onSendMessage(txtMsg));
    txtMsg.setOnAction(e -> onSendMessage(txtMsg));

    inputBar.getChildren().addAll(btnToggleVU, txtMsg, btnSend);

    centerArea.getChildren().addAll(header, chatContainer, inputBar);

    chatPane.setLeft(sidebar);
    chatPane.setCenter(centerArea);

    btnTutorial.setOnAction(e -> {
      List<TutorialOverlay.TutorialStep> steps = new ArrayList<>();
      steps.add(new TutorialOverlay.TutorialStep(
          sidebar,
          "Diretrizes do Jardim",
          "Bem-vindo ao E.D.E.N.. Esta e a sua estacao de comunicacao segura. Siga estas diretrizes para se familiarizar com os recursos avancados do sistema."));
      steps.add(new TutorialOverlay.TutorialStep(
          groupList,
          "Salas e Grupos Protegidos",
          "Aqui ficam os grupos dos quais voce faz parte. As comunicacoes em grupo sao distribuidas em tempo real para todos os membros autorizados."));
      steps.add(new TutorialOverlay.TutorialStep(
          grpBtns,
          "Gerenciamento de Grupos",
          "Use '+ Criar/Entrar' para abrir uma nova sala ou ingressar em uma existente, e '- Sair' para se desligar do grupo selecionado."));
      steps.add(new TutorialOverlay.TutorialStep(
          grpBtns2,
          "Frequencias Ativas (Lista Global)",
          "Solicita ao servidor a listagem completa de todas as salas ativas na rede para que voce possa ingressar em novas operacoes."));
      steps.add(new TutorialOverlay.TutorialStep(
          onlineUsersList,
          "Agentes Online & Canais Privados",
          "Exibe todos os agentes conectados. Clique em qualquer agente para abrir uma frequencia de transmissao privada e direta (PVT)."));
      steps.add(new TutorialOverlay.TutorialStep(
          header,
          "Controles de Canal, Bloqueio e Detalhes",
          "No topo da conversa, voce encontra acoes especiais: em chats privados, use '\u2298 Bloquear' para restringir comunicacoes mutuas; em grupos, use 'Detalhes' para inspecionar os membros da sala."));
      steps.add(new TutorialOverlay.TutorialStep(
          btnToggleVU,
          "Transmissao Classificada (Modo VU)",
          "Ative o botao '\uD83D\uDD12 VU' para enviar mensagens de Visualizacao Unica. O conteudo so podera ser lido uma unica vez por cada destinatario em um pop-up protegido que expira permanentemente."));
      steps.add(new TutorialOverlay.TutorialStep(
          inputBar,
          "Barra de Transmissao & Ticks em Tempo Real",
          "Digite suas mensagens aqui. Suas transmissoes contam com rastreamento: \uD83D\uDD52 (Enviando), \u2713 (Servidor), \u2713\u2713 Lima (Entregue), \u2713\u2713 Verde Neon (Lido por todos) e \u2715 (Erro/Bloqueio)."));

      TutorialOverlay overlay = new TutorialOverlay(root, steps);
      overlay.start();
    });

    return chatPane;
  }

  // =========================================================================
  // CELL FACTORY - Estilo dos itens da lista
  // =========================================================================
  private ListCell<String> createStyledCell() {
    return new ListCell<String>() {
      @Override
      protected void updateItem(String item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
          setText(null);
          setGraphic(null);
          setStyle("-fx-background-color: transparent;");
          setOnMouseEntered(null);
          setOnMouseExited(null);
        } else {
          setText(null);

          HBox row = new HBox();
          row.setAlignment(Pos.CENTER_LEFT);

          Label nameLbl = new Label(item);
          nameLbl.setFont(Font.font("Segoe UI", 13));
          nameLbl.setTextFill(Color.web("#d8e87d"));
          HBox.setHgrow(nameLbl, Priority.ALWAYS);
          nameLbl.setMaxWidth(Double.MAX_VALUE);

          row.getChildren().add(nameLbl);

          int unread = unreadCounts.getOrDefault(item, unreadCounts.getOrDefault("[PVT] " + item, 0));

          if (unread > 0) {
            Label badge = new Label(String.valueOf(unread));
            badge.setStyle(
                "-fx-background-color: #c9d873; -fx-text-fill: #1a1e0b; -fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 1px 6px; -fx-background-radius: 10px;");
            row.getChildren().add(badge);
          }

          setGraphic(row);

          Runnable updateStyle = () -> {
            if (isSelected()) {
              nameLbl.setTextFill(Color.web("#1a1e0b"));
              setStyle(
                  "-fx-background-color: #c9d873; -fx-background-radius: 8px; -fx-padding: 8px 12px;");
            } else if (isHover()) {
              nameLbl.setTextFill(Color.web("#e5e8d7"));
              setStyle(
                  "-fx-background-color: rgba(91, 102, 35, 0.45); -fx-background-radius: 8px; -fx-padding: 8px 12px; -fx-cursor: hand;");
            } else {
              nameLbl.setTextFill(Color.web("#d8e87d"));
              setStyle("-fx-background-color: transparent; -fx-padding: 8px 12px; -fx-cursor: hand;");
            }
          };

          updateStyle.run();

          // Adicionando os listeners de hover interativo
          setOnMouseEntered(e -> updateStyle.run());
          setOnMouseExited(e -> updateStyle.run());
          selectedProperty().addListener((obs, old, isSel) -> updateStyle.run());
        }
      }
    };
  }

  // =========================================================================
  // ACOES
  // =========================================================================
  private void onJoinGroup() {
    showInputOverlay("Criar / Entrar em Grupo", "Digite o nome do grupo:", resultado -> {
      if (resultado != null && !resultado.trim().isEmpty()) {
        String grupo = resultado.trim();
        if (grupo.startsWith("@")) {
          showErrorOverlay("Nome Invalido", "Nomes de grupo nao podem comecar com '@'. Selecione o usuario na lista 'Usuarios Online' para enviar mensagens privadas.");
          return;
        }
        if (noP2P == null) return;
        new Thread(() -> {
          boolean entrou = noP2P.criarOuEntrarGrupo(grupo);
          Platform.runLater(() -> {
            if (!masterGroupData.contains(grupo)) {
              masterGroupData.add(grupo);
            }
            groupList.getSelectionModel().select(grupo);
            if (entrou) {
              addChatBubble(grupo, "SYSTEM", "Voc\u00EA entrou no grupo " + grupo + ".", false, false, true);
            }
            atualizarIndicadorP2P();
          });
        }, "Thread-JoinGrupoP2P").start();
      }
    });
  }

  private void onLeaveGroup() {
    String selected = groupList.getSelectionModel().getSelectedItem();
    if (selected == null || noP2P == null)
      return;

    new Thread(() -> {
      boolean saiu = noP2P.sairGrupo(selected);
      Platform.runLater(() -> {
        if (saiu) {
          addChatBubble(selected, "SYSTEM", "Voc\u00EA saiu do grupo.", false, false, true);
          masterGroupData.remove(selected);
          chatHistories.remove(selected);
          unreadCounts.remove(selected);
          knownGroupMembers.remove(selected);
          unreadMessageIds.remove(selected);
          if (!masterGroupData.isEmpty()) {
            groupList.getSelectionModel().selectFirst();
          } else {
            currentChat = null;
            lblChatHeader.setText("Selecione um grupo ou usuario");
            chatScroll.setContent(null);
          }
          atualizarIndicadorP2P();
        }
      });
    }, "Thread-LeaveGrupoP2P").start();
  }

  private void onListGroups() {
    if (noP2P == null)
      return;

    List<String> gruposList = noP2P.getEstrutura().listarNomesGrupos();
    if (gruposList.isEmpty()) {
      showErrorOverlay("Grupos na Rede P2P", "Nenhum grupo ativo no momento. Crie o primeiro!");
      return;
    }

    showChoiceOverlay("Grupos Disponiveis (Estrutura Local)", "Selecione um grupo para entrar:", gruposList,
        grupoEscolhido -> {
          if (grupoEscolhido != null && noP2P != null) {
            new Thread(() -> {
              boolean entrou = noP2P.criarOuEntrarGrupo(grupoEscolhido);
              Platform.runLater(() -> {
                if (!masterGroupData.contains(grupoEscolhido)) {
                  masterGroupData.add(grupoEscolhido);
                }
                groupList.getSelectionModel().select(grupoEscolhido);
                if (entrou) {
                  addChatBubble(grupoEscolhido, "SYSTEM",
                      "Voc\u00EA entrou no grupo " + grupoEscolhido + ".", false, false, true);
                }
                atualizarIndicadorP2P();
              });
            }, "Thread-JoinGrupoListaP2P").start();
          }
        });
  }

  private void sincronizarListasComEstrutura() {
    if (noP2P == null || eu == null) return;
    List<MembroInfo> peers = noP2P.getEstrutura().listarPeers();
    List<String> outrosPeers = new ArrayList<>();
    for (MembroInfo m : peers) {
      if (!m.getNome().equalsIgnoreCase(eu.getNome())) {
        outrosPeers.add(m.getNome());
      }
    }
    masterUsersData.setAll(outrosPeers);

    List<String> meusGrupos = noP2P.getEstrutura().listarGruposDoUsuario(eu.getNome());
    for (String g : meusGrupos) {
      if (!masterGroupData.contains(g)) {
        masterGroupData.add(g);
      }
    }
    masterGroupData.removeIf(g -> !meusGrupos.contains(g));
    atualizarIndicadorP2P();
  }

  private void refreshOnlineUsers() {
    sincronizarListasComEstrutura();
  }

  private void switchChatTo(String chatId) {
    currentChat = chatId;

    // Hide empty state and show scroll
    if (emptyStateBox != null)
      emptyStateBox.setVisible(false);
    if (chatScroll != null)
      chatScroll.setVisible(true);

    // Clear unread counts for this chat
    if (unreadCounts.containsKey(chatId)) {
      unreadCounts.remove(chatId);
      if (chatId.startsWith("[PVT] "))
        onlineUsersList.refresh();
      else
        groupList.refresh();
    }

    // Dispara confirmacoes de leitura (Status 3 = Lido) para mensagens pendentes desta conversa
    if (unreadMessageIds.containsKey(chatId)) {
      List<MessageConfirmTask> pending = unreadMessageIds.remove(chatId);
      if (pending != null && noP2P != null) {
        for (MessageConfirmTask task : pending) {
          String destinoConfirm = task.isPrivate ? ("@" + eu.getNome()) : chatId;
          noP2P.enviarConfirmLeitura(task.idMensagem, task.senderName, destinoConfirm);
        }
      }
    }

    // Animar a troca do header
    FadeTransition headerFade = new FadeTransition(Duration.millis(200), lblChatHeader);
    headerFade.setFromValue(0.3);
    headerFade.setToValue(1.0);
    headerFade.play();

    HBox parentHeader = (HBox) lblChatHeader.getParent();
    if (parentHeader != null) {
      parentHeader.getChildren().clear();
      parentHeader.getChildren().add(lblChatHeader);
      HBox.setHgrow(lblChatHeader, Priority.ALWAYS);
      lblChatHeader.setMaxWidth(Double.MAX_VALUE);

      if (chatId.startsWith("[PVT] ")) {
        String targetUser = chatId.substring(6);
        lblChatHeader.setText("Mensagem Privada: " + targetUser);

        boolean estaBloqueado = meusBloqueados.contains(targetUser);
        Button btnBlockAction = new Button(estaBloqueado ? "\u2298 Desbloquear" : "\u2298 Bloquear");
        btnBlockAction.setStyle(estaBloqueado
            ? "-fx-background-color: rgba(160, 100, 20, 0.30); -fx-text-fill: #d4b06a; -fx-border-color: #d4b06a; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-font-weight: bold;"
            : "-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-border-color: #5b6623; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-font-weight: bold;");

        btnBlockAction.setOnAction(e -> {
          final NoP2P noRef = this.noP2P;
          if (meusBloqueados.contains(targetUser)) {
            meusBloqueados.remove(targetUser);
            btnBlockAction.setText("\u2298 Bloquear");
            btnBlockAction.setStyle("-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-border-color: #5b6623; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-font-weight: bold;");
            if (noRef != null) {
              new Thread(() -> noRef.desbloquear(targetUser), "Thread-UnblockUserP2P").start();
            }
          } else {
            meusBloqueados.add(targetUser);
            btnBlockAction.setText("\u2298 Desbloquear");
            btnBlockAction.setStyle("-fx-background-color: rgba(160, 100, 20, 0.30); -fx-text-fill: #d4b06a; -fx-border-color: #d4b06a; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-font-weight: bold;");
            if (noRef != null) {
              new Thread(() -> noRef.bloquear(targetUser), "Thread-BlockUserP2P").start();
            }
          }
        });
        parentHeader.getChildren().add(btnBlockAction);

      } else {
        lblChatHeader.setText("Grupo: " + chatId);

        Button btnDetails = new Button("Detalhes");
        SVGPath menuIcon = new SVGPath();
        menuIcon.setContent("M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z");
        menuIcon.setFill(Color.web("#c9d873"));
        btnDetails.setGraphic(menuIcon);
        btnDetails.setStyle(
            "-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-font-size: 12px; -fx-cursor: hand; -fx-border-color: #5b6623; -fx-border-radius: 12px; -fx-padding: 4px 10px;");
        btnDetails.setOnAction(e -> showGroupDetailsOverlay(chatId));
        parentHeader.getChildren().add(btnDetails);
      }
    }

    // Buscar ou criar historico com auto-scroll reativo
    VBox history = obterOuCriarHistorico(chatId);
    chatScroll.setContent(history);

    // Animar entrada do chat
    history.setOpacity(0);
    TranslateTransition slide = new TranslateTransition(Duration.millis(200), history);
    slide.setFromY(15);
    slide.setToY(0);
    slide.play();

    FadeTransition chatFade = new FadeTransition(Duration.millis(250), history);
    chatFade.setFromValue(0.0);
    chatFade.setToValue(1.0);
    chatFade.play();

    rolarChatParaFim();
  }

  private VBox obterOuCriarHistorico(String chatId) {
    if (!chatHistories.containsKey(chatId)) {
      VBox newHistory = new VBox(10);
      newHistory.setPadding(new Insets(15));
      // Auto-scroll imediato quando novos elementos sao adicionados ao historico
      newHistory.heightProperty().addListener((obs, oldVal, newVal) -> {
        if (chatScroll != null && chatScroll.getContent() == newHistory) {
          Platform.runLater(() -> {
            chatScroll.layout();
            chatScroll.setVvalue(1.0);
          });
        }
      });
      chatHistories.put(chatId, newHistory);
    }
    return chatHistories.get(chatId);
  }

  private void rolarChatParaFim() {
    Platform.runLater(() -> {
      if (chatScroll != null) {
        chatScroll.layout();
        Platform.runLater(() -> {
          if (chatScroll != null) {
            chatScroll.setVvalue(1.0);
          }
        });
      }
    });
  }

  private void onSendMessage(TextField txtMsg) {
    String msg = txtMsg.getText();
    if (msg == null || msg.trim().isEmpty() || currentChat == null || noP2P == null)
      return;

    String idMensagem;
    boolean sentAsVu = isVuMode;
    if (currentChat.startsWith("[PVT] ")) {
      String destino = currentChat.substring(6);
      if (meusBloqueados.contains(destino)) {
        showErrorOverlay("Usuario Bloqueado", "Voce bloqueou este usuario. Desbloqueie-o para poder enviar mensagens.");
        return;
      }
      idMensagem = noP2P.enviarMensagemPrivada(destino, msg, sentAsVu);
    } else {
      idMensagem = noP2P.enviarMensagemGrupo(currentChat, msg, sentAsVu);
    }

    if (idMensagem != null) {
      messageStatusMap.put(idMensagem, 0);
    }

    addChatBubble(currentChat, eu.getNome(), msg, true, false, false, idMensagem, sentAsVu);
    txtMsg.clear();

    if (isVuMode && btnToggleVURef != null) {
      isVuMode = false;
      btnToggleVURef.setSelected(false);
      btnToggleVURef.setStyle(
          "-fx-background-color: transparent; -fx-text-fill: #c9d873; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-background-radius: 20px; -fx-padding: 8px 12px; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand;");
    }
  }

  // =========================================================================
  // BOLHAS DE CHAT E DETALHES
  // =========================================================================
  private Color getColorForName(String name) {
    int hash = name.hashCode();
    // Generate a deterministic color in the EDEN palette range
    int[] palette = {
        0xc4a05a, 0x8c9e5e, 0x5b6623, 0x79874c, 0xc9d873, 0xa0b050, 0x8a9b3a
    };
    int colorHex = palette[Math.abs(hash) % palette.length];
    return Color.web(String.format("#%06x", colorHex));
  }

  private void addChatBubble(String chatId, String senderName, String text, boolean sentByMe, boolean isPrivate,
      boolean isSystem) {
    addChatBubble(chatId, senderName, text, sentByMe, isPrivate, isSystem, null, false);
  }

  private void addChatBubble(String chatId, String senderName, String text, boolean sentByMe, boolean isPrivate,
      boolean isSystem, String idMensagem, boolean isVisualizacaoUnica) {
    VBox history = obterOuCriarHistorico(chatId);

    HBox row = new HBox();
    row.setPadding(new Insets(4, 0, 4, 0));

    if (isSystem) {
      Label lblSys = new Label("-- " + text + " --");
      lblSys.setFont(Font.font("Consolas", 11));
      lblSys.setTextFill(Color.web("#8a9b3a"));
      lblSys.setAlignment(Pos.CENTER);
      row.setAlignment(Pos.CENTER);
      row.getChildren().add(lblSys);
    } else {
      VBox bubbleContainer = new VBox(4);
      bubbleContainer.setMaxWidth(400);

      // Avatar and Name header (para mensagens de terceiros)
      HBox header = new HBox(6);
      header.setAlignment(Pos.CENTER_LEFT);

      Circle avatar = new Circle(10, getColorForName(senderName));
      Label initial = new Label(senderName.substring(0, 1).toUpperCase());
      initial.setFont(Font.font("Segoe UI", FontWeight.BOLD, 10));
      initial.setTextFill(Color.web("#1a1e0b"));
      StackPane avatarStack = new StackPane(avatar, initial);

      Label nameLbl = new Label(senderName);
      nameLbl.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
      nameLbl.setTextFill(Color.web("#c9d873"));

      String timestamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
      Label timeLbl = new Label(timestamp);
      timeLbl.setFont(Font.font("Consolas", 10));
      timeLbl.setStyle("-fx-text-fill: #a4b455;");

      HBox metaBox = new HBox(3);
      metaBox.setAlignment(Pos.CENTER_RIGHT);
      metaBox.setPadding(new Insets(2, 0, 0, 0));
      metaBox.getChildren().add(timeLbl);

      if (sentByMe) {
        if (isVisualizacaoUnica) {
          Label lblVU = new Label(" \uD83D\uDD12 VU ");
          lblVU.setFont(Font.font("Segoe UI", FontWeight.BOLD, 10));
          lblVU.setStyle("-fx-text-fill: #8a9b3a; -fx-font-weight: bold;");
          metaBox.getChildren().add(lblVU);
        }
        Label lblTick = new Label(" \uD83D\uDD52"); // Relogio: Enviando / aguardando servidor
        lblTick.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 11));
        lblTick.setStyle("-fx-text-fill: #8a9b3a;");
        if (idMensagem != null) {
          messageTickLabels.put(idMensagem, lblTick);
        }
        metaBox.getChildren().add(lblTick);
      }

      VBox bubble = new VBox(2);
      bubble.setPadding(new Insets(8, 12, 6, 12));

      if (sentByMe) {
        bubble.setStyle(
            "-fx-background-color: rgba(45, 58, 12, 0.98); -fx-background-radius: 15px 3px 15px 15px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.22), 5, 0, -2, 2);");

        Label lblMsg = new Label(isVisualizacaoUnica ? ("\uD83D\uDD12 " + text + " [VU]") : text);
        lblMsg.setWrapText(true);
        lblMsg.setFont(Font.font("Segoe UI", 13));
        lblMsg.setStyle("-fx-text-fill: #e5e8d7;");

        bubbleContainer.setAlignment(Pos.CENTER_RIGHT);
        bubble.getChildren().addAll(lblMsg, metaBox);
      } else {
        header.getChildren().addAll(avatarStack, nameLbl);
        bubble.setStyle(
            "-fx-background-color: rgba(62, 80, 22, 0.95); -fx-background-radius: 3px 15px 15px 15px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.18), 5, 0, 2, 2);");
        if (isPrivate) {
          bubble.setStyle(
              "-fx-background-color: rgba(55, 72, 18, 0.97); -fx-background-radius: 3px 15px 15px 15px; -fx-border-color: #8a9b3a; -fx-border-width: 1.5px; -fx-border-radius: 3px 15px 15px 15px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.18), 5, 0, 2, 2);");
        }

        bubbleContainer.setAlignment(Pos.CENTER_LEFT);

        if (meusBloqueados.contains(senderName) || "~BLOCKED~".equals(text)) {
          Label lblBlocked = new Label("\u2298 [Mensagem de usuario bloqueado]");
          lblBlocked.setFont(Font.font("Segoe UI", 12));
          lblBlocked.setStyle("-fx-text-fill: #6b7b4a; -fx-font-style: italic;");
          bubble.getChildren().addAll(header, lblBlocked, metaBox);
        } else if (isVisualizacaoUnica) {
          if (idMensagem != null && openedVuMessageIds.contains(idMensagem)) {
            Label lblExpired = new Label("\uD83D\uDD12 Transmissao Classificada Expirada");
            lblExpired.setFont(Font.font("Segoe UI", 12));
            lblExpired.setStyle("-fx-text-fill: #6b7b4a; -fx-font-style: italic;");
            bubble.getChildren().addAll(header, lblExpired, metaBox);
          } else {
            Button btnOpenVU = new Button("\uD83D\uDD12 Abrir Transmissao Classificada (1x)");
            btnOpenVU.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            btnOpenVU.setStyle(
                "-fx-background-color: rgba(40, 55, 12, 0.9); -fx-text-fill: #c9d873; -fx-border-color: #8a9b3a; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-padding: 6px 12px; -fx-cursor: hand;");
            btnOpenVU.setOnAction(e -> showVuModalOverlay(idMensagem, senderName, text, chatId, isPrivate, btnOpenVU));
            bubble.getChildren().addAll(header, btnOpenVU, metaBox);
          }
        } else {
          Label lblMsg = new Label(text);
          lblMsg.setWrapText(true);
          lblMsg.setFont(Font.font("Segoe UI", 13));
          lblMsg.setStyle("-fx-text-fill: #d8e87d;");
          bubble.getChildren().addAll(header, lblMsg, metaBox);
        }
      }

      bubbleContainer.getChildren().add(bubble);

      row.getChildren().add(bubbleContainer);
      if (sentByMe)
        row.setAlignment(Pos.CENTER_RIGHT);
      else
        row.setAlignment(Pos.CENTER_LEFT);
    }

    // Animate entrance
    row.setOpacity(0);
    row.setTranslateY(10);

    history.getChildren().add(row);

    FadeTransition fade = new FadeTransition(Duration.millis(200), row);
    fade.setFromValue(0);
    fade.setToValue(1);
    fade.play();

    TranslateTransition slide = new TranslateTransition(Duration.millis(200), row);
    slide.setFromY(10);
    slide.setToY(0);
    slide.play();

    if (currentChat != null && currentChat.equals(chatId)) {
      rolarChatParaFim();
    }
  }

  private void showVuModalOverlay(String idMensagem, String senderName, String secretText, String chatId, boolean isPrivate, Button btnOpenVU) {
    StackPane overlay = new StackPane();
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.82);");
    overlay.setPadding(new Insets(20));

    VBox modalCard = new VBox(15);
    modalCard.setMaxWidth(420);
    modalCard.setPadding(new Insets(25));
    modalCard.setAlignment(Pos.CENTER);
    modalCard.setStyle(
        "-fx-background-color: #232d0f; -fx-border-color: #8a9b3a; -fx-border-width: 2px; -fx-border-radius: 14px; -fx-background-radius: 14px; -fx-effect: dropshadow(gaussian, rgba(60,80,20,0.7), 16, 0, 0, 0);");

    Label title = new Label("\uD83D\uDD12 Transmissao Classificada — Acesso Unico");
    title.setFont(Font.font("Impact", FontWeight.BOLD, 16));
    title.setTextFill(Color.web("#c9d873"));
    title.setTextAlignment(TextAlignment.CENTER);
    title.setWrapText(true);

    Label subtitle = new Label("Agente: " + senderName);
    subtitle.setFont(Font.font("Consolas", FontWeight.NORMAL, 12));
    subtitle.setTextFill(Color.web("#8a9b3a"));

    Separator divider = new Separator();
    divider.setStyle("-fx-background-color: #5b6623; -fx-opacity: 0.6;");

    Label content = new Label(secretText);
    content.setWrapText(true);
    content.setFont(Font.font("Segoe UI", FontWeight.BOLD, 15));
    content.setTextFill(Color.web("#e5e8d7"));
    content.setStyle("-fx-background-color: rgba(50,68,15,0.7); -fx-padding: 15px; -fx-background-radius: 10px;");

    Label warning = new Label("[ ATENCAO ] Esta transmissao expira permanentemente ao fechar este painel.");
    warning.setFont(Font.font("Consolas", 11));
    warning.setTextFill(Color.web("#d4a82a"));
    warning.setWrapText(true);
    warning.setTextAlignment(TextAlignment.CENTER);

    Button btnClose = new Button("\u2713 Confirmar Leitura e Encerrar");
    btnClose.setStyle(
        "-fx-background-color: linear-gradient(to bottom, #8a9b3a, #5b6623); -fx-text-fill: #e5e8d7; -fx-font-weight: bold; -fx-font-size: 13px; -fx-background-radius: 20px; -fx-padding: 8px 20px; -fx-cursor: hand; -fx-border-color: #3f4a23; -fx-border-radius: 20px; -fx-border-width: 1px;");

    Runnable doCloseAndExpire = () -> {
      root.getChildren().remove(overlay);
      if (idMensagem != null) {
        openedVuMessageIds.add(idMensagem);
        // Envia confirmacao de leitura (Status 3 = Lido) diretamente ao autor via UDP
        if (noP2P != null) {
          String destinoConfirm = isPrivate ? ("@" + eu.getNome()) : chatId;
          noP2P.enviarConfirmLeitura(idMensagem, senderName, destinoConfirm);
        }
      }
      if (btnOpenVU != null) {
        btnOpenVU.setText("\uD83D\uDD12 Transmissao Expirada");
        btnOpenVU.setDisable(true);
        btnOpenVU.setStyle("-fx-background-color: rgba(30, 38, 10, 0.7); -fx-text-fill: #6b7b4a; -fx-border-color: #3f4a23; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-padding: 6px 12px;");
      }
    };

    btnClose.setOnAction(e -> doCloseAndExpire.run());

    modalCard.getChildren().addAll(title, subtitle, divider, content, warning, btnClose);
    overlay.getChildren().add(modalCard);

    root.getChildren().add(overlay);
  }

  // =========================================================================
  // OVERLAY DE ERRO
  // =========================================================================
  // OVERLAY DE DETALHES DO GRUPO
  // =========================================================================
  private void showGroupDetailsOverlay(String grupo) {
    VBox box = new VBox(15);
    box.setAlignment(Pos.TOP_CENTER);
    box.setMaxSize(350, 400);
    box.setStyle(
        "-fx-background-color: #232d0f;" +
            "-fx-border-color: #8a9b3a; -fx-border-width: 2px;" +
            "-fx-background-radius: 14px; -fx-border-radius: 14px;" +
            "-fx-padding: 30px;" +
            "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.45), 15, 0, 0, 5);");

    Label lblTitle = new Label("Detalhes do Grupo");
    lblTitle.setFont(Font.font("Impact", FontWeight.BOLD, 22));
    lblTitle.setTextFill(Color.web("#c9d873"));

    Label lblGroup = new Label(grupo);
    lblGroup.setFont(Font.font("Segoe UI", FontWeight.BOLD, 18));
    lblGroup.setTextFill(Color.web("#e5e8d7"));

    Label lblMembers = new Label("Membros no Servidor:");
    lblMembers.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
    lblMembers.setTextFill(Color.web("#8a9b3a"));

    ListView<String> membersList = new ListView<>();
    membersList.setStyle("-fx-background-color: rgba(40,58,12,0.5); -fx-background-radius: 8px;");

    StackPane overlay = new StackPane();

    Runnable closeOverlay = () -> {
      FadeTransition fadeOut = new FadeTransition(Duration.millis(200), overlay);
      fadeOut.setFromValue(1);
      fadeOut.setToValue(0);
      fadeOut.setOnFinished(ev -> root.getChildren().remove(overlay));
      fadeOut.play();
    };

    membersList.setCellFactory(lv -> new ListCell<String>() {
      @Override
      protected void updateItem(String item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
          setText(null);
          setGraphic(null);
          setStyle("-fx-background-color: transparent;");
        } else {
          HBox cellBox = new HBox(10);
          cellBox.setAlignment(Pos.CENTER_LEFT);
          Label lblName = new Label(item);
          lblName.setTextFill(Color.web("#d8e87d"));
          lblName.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
          HBox.setHgrow(lblName, Priority.ALWAYS);
          lblName.setMaxWidth(Double.MAX_VALUE);

          cellBox.getChildren().add(lblName);

          if (!item.contains("(Voc\u00EA)")) {
            SVGPath pvtIcon = new SVGPath();
            pvtIcon.setContent("M2.01 21L23 12 2.01 3 2 10l15 2-15 2z");
            pvtIcon.setFill(Color.web("#8a9b3a"));

            Button btnPvt = new Button();
            btnPvt.setGraphic(pvtIcon);
            btnPvt.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 0;");
            addHoverScale(btnPvt);

            btnPvt.setOnAction(e -> {
              closeOverlay.run();
              groupList.getSelectionModel().clearSelection();
              String nomePuro = item.contains(" \u2014 ") ? item.substring(0, item.indexOf(" \u2014 ")).trim() : item;
              switchChatTo("[PVT] " + nomePuro);
            });

            cellBox.getChildren().add(btnPvt);
          }

          setGraphic(cellBox);
          setStyle(
              "-fx-background-color: transparent; -fx-padding: 8px; -fx-border-color: #3f4a23; -fx-border-width: 0 0 1px 0;");
        }
      }
    });

    membersList.getItems().add(eu.getNome() + " (Voc\u00EA) \u2014 " + eu.getIp() + ":" + eu.getPorta());
    if (noP2P != null) {
      for (MembroInfo m : noP2P.getEstrutura().listarMembrosGrupo(grupo)) {
        if (!m.getNome().equalsIgnoreCase(eu.getNome())) {
          membersList.getItems().add(m.getNome() + " \u2014 " + m.getIp() + ":" + m.getPorta());
        }
      }
    }

    HBox buttons = new HBox(12);
    buttons.setAlignment(Pos.CENTER);

    Button btnClose = new Button("Fechar");
    btnClose.getStyleClass().add("btn-eden");

    Button btnLeave = new Button("Sair do Grupo");
    btnLeave.setStyle(
        "-fx-background-color: rgba(120, 35, 35, 0.80); -fx-text-fill: #e5c0c0; -fx-background-radius: 20px; -fx-border-color: #7a2828; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 8px 20px; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

    buttons.getChildren().addAll(btnClose, btnLeave);
    box.getChildren().addAll(lblTitle, lblGroup, lblMembers, membersList, buttons);
    overlay.getChildren().add(box);
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.65);");

    btnClose.setOnAction(e -> closeOverlay.run());
    btnLeave.setOnAction(e -> {
      closeOverlay.run();
      // Reuse the existing leave logic
      if (masterGroupData.contains(grupo)) {
        groupList.getSelectionModel().select(grupo);
        onLeaveGroup();
      }
    });

    overlay.setOpacity(0);
    root.getChildren().add(overlay);
    FadeTransition fadeIn = new FadeTransition(Duration.millis(200), overlay);
    fadeIn.setFromValue(0);
    fadeIn.setToValue(1);
    fadeIn.play();
  }

  // =========================================================================
  // OVERLAY DE ERRO (substitui Alert)
  // =========================================================================
  private void showErrorOverlay(String title, String message) {
    showErrorOverlay(title, message, null);
  }

  private void showErrorOverlay(String title, String message, Runnable onOkAction) {
    VBox errorBox = new VBox(15);
    errorBox.setAlignment(Pos.CENTER);
    errorBox.setMaxSize(420, 260);
    errorBox.setStyle(
        "-fx-background-color: #232d0f;" +
            "-fx-border-color: #8a9b3a; -fx-border-width: 2px;" +
            "-fx-background-radius: 14px; -fx-border-radius: 14px;" +
            "-fx-padding: 30px;" +
            "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.45), 15, 0, 0, 5);");

    Label lblTitle = new Label("[!] " + title);
    lblTitle.setFont(Font.font("Impact", FontWeight.BOLD, 26));
    lblTitle.setTextFill(Color.web("#c9d873"));

    Label lblMsg = new Label(message);
    lblMsg.setFont(Font.font("Segoe UI", 15));
    lblMsg.setTextFill(Color.web("#a4b455"));
    lblMsg.setWrapText(true);
    lblMsg.setTextAlignment(TextAlignment.CENTER);

    Button btnOk = new Button("Reconhecer");
    btnOk.getStyleClass().add("btn-eden");

    errorBox.getChildren().addAll(lblTitle, lblMsg, btnOk);

    StackPane overlay = new StackPane(errorBox);
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.65);");

    btnOk.setOnAction(e -> {
      FadeTransition fadeOut = new FadeTransition(Duration.millis(200), overlay);
      fadeOut.setFromValue(1);
      fadeOut.setToValue(0);
      fadeOut.setOnFinished(ev -> {
        root.getChildren().remove(overlay);
        if (onOkAction != null) {
          onOkAction.run();
        }
      });
      fadeOut.play();
    });

    overlay.setOpacity(0);
    root.getChildren().add(overlay);
    FadeTransition fadeIn = new FadeTransition(Duration.millis(200), overlay);
    fadeIn.setFromValue(0);
    fadeIn.setToValue(1);
    fadeIn.play();
  }

  // =========================================================================
  // OVERLAY DE INPUT CUSTOMIZADO (substitui TextInputDialog)
  // =========================================================================
  private void showInputOverlay(String title, String prompt, java.util.function.Consumer<String> onConfirm) {
    VBox box = new VBox(15);
    box.setAlignment(Pos.CENTER);
    box.setMaxSize(440, 280);
    box.setStyle(
        "-fx-background-color: #232d0f;" +
            "-fx-border-color: #8a9b3a; -fx-border-width: 2px;" +
            "-fx-background-radius: 14px; -fx-border-radius: 14px;" +
            "-fx-padding: 30px;" +
            "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.45), 15, 0, 0, 5);");

    Label lblTitle = new Label(title);
    lblTitle.setFont(Font.font("Impact", FontWeight.BOLD, 24));
    lblTitle.setTextFill(Color.web("#c9d873"));

    Label lblPrompt = new Label(prompt);
    lblPrompt.setFont(Font.font("Segoe UI", 14));
    lblPrompt.setTextFill(Color.web("#a4b455"));

    TextField txtInput = new TextField();
    txtInput.setMaxWidth(300);
    txtInput.setStyle(
        "-fx-background-color: rgba(70,90,25,0.45); -fx-text-fill: #e5e8d7; -fx-prompt-text-fill: #8a9b3a; -fx-background-radius: 20px; -fx-padding: 10px 18px; -fx-font-size: 14px;");

    HBox buttons = new HBox(12);
    buttons.setAlignment(Pos.CENTER);

    Button btnOk = new Button("Confirmar");
    btnOk.getStyleClass().add("btn-eden");

    Button btnCancel = new Button("Cancelar");
    btnCancel.setStyle(
        "-fx-background-color: rgba(70, 85, 28, 0.5); -fx-text-fill: #c9d873; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 8px 20px; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

    buttons.getChildren().addAll(btnOk, btnCancel);
    box.getChildren().addAll(lblTitle, lblPrompt, txtInput, buttons);

    StackPane overlay = new StackPane(box);
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.65);");

    Runnable closeOverlay = () -> {
      FadeTransition fadeOut = new FadeTransition(Duration.millis(200), overlay);
      fadeOut.setFromValue(1);
      fadeOut.setToValue(0);
      fadeOut.setOnFinished(ev -> root.getChildren().remove(overlay));
      fadeOut.play();
    };

    btnOk.setOnAction(e -> {
      String val = txtInput.getText();
      closeOverlay.run();
      onConfirm.accept(val);
    });
    txtInput.setOnAction(e -> btnOk.fire());
    btnCancel.setOnAction(e -> closeOverlay.run());

    overlay.setOpacity(0);
    root.getChildren().add(overlay);
    FadeTransition fadeIn = new FadeTransition(Duration.millis(200), overlay);
    fadeIn.setFromValue(0);
    fadeIn.setToValue(1);
    fadeIn.play();

    txtInput.requestFocus();
  }

  // =========================================================================
  // OVERLAY DE ESCOLHA CUSTOMIZADO (substitui ChoiceDialog)
  // =========================================================================
  private void showChoiceOverlay(String title, String prompt, List<String> options,
      java.util.function.Consumer<String> onConfirm) {
    VBox box = new VBox(15);
    box.setAlignment(Pos.CENTER);
    box.setMaxSize(440, 380);
    box.setStyle(
        "-fx-background-color: #232d0f;" +
            "-fx-border-color: #8a9b3a; -fx-border-width: 2px;" +
            "-fx-background-radius: 14px; -fx-border-radius: 14px;" +
            "-fx-padding: 30px;" +
            "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.45), 15, 0, 0, 5);");

    Label lblTitle = new Label(title);
    lblTitle.setFont(Font.font("Impact", FontWeight.BOLD, 24));
    lblTitle.setTextFill(Color.web("#c9d873"));

    Label lblPrompt = new Label(prompt);
    lblPrompt.setFont(Font.font("Segoe UI", 14));
    lblPrompt.setTextFill(Color.web("#a4b455"));

    ListView<String> listOptions = new ListView<>();
    listOptions.getItems().addAll(options);
    listOptions.setMaxHeight(160);
    listOptions.setMaxWidth(300);
    listOptions.setStyle("-fx-background-color: rgba(40,58,12,0.5); -fx-background-radius: 8px;");
    listOptions.setCellFactory(lv -> createStyledCell());
    listOptions.getSelectionModel().selectFirst();

    HBox buttons = new HBox(12);
    buttons.setAlignment(Pos.CENTER);

    Button btnOk = new Button("Entrar");
    btnOk.getStyleClass().add("btn-eden");

    Button btnCancel = new Button("Cancelar");
    btnCancel.setStyle(
        "-fx-background-color: rgba(70, 85, 28, 0.5); -fx-text-fill: #c9d873; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 8px 20px; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

    buttons.getChildren().addAll(btnOk, btnCancel);
    box.getChildren().addAll(lblTitle, lblPrompt, listOptions, buttons);

    StackPane overlay = new StackPane(box);
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.65);");

    Runnable closeOverlay = () -> {
      FadeTransition fadeOut = new FadeTransition(Duration.millis(200), overlay);
      fadeOut.setFromValue(1);
      fadeOut.setToValue(0);
      fadeOut.setOnFinished(ev -> root.getChildren().remove(overlay));
      fadeOut.play();
    };

    btnOk.setOnAction(e -> {
      String selected = listOptions.getSelectionModel().getSelectedItem();
      closeOverlay.run();
      if (selected != null)
        onConfirm.accept(selected);
    });
    btnCancel.setOnAction(e -> closeOverlay.run());

    // Duplo clique para entrar direto
    listOptions.setOnMouseClicked(e -> {
      if (e.getClickCount() == 2)
        btnOk.fire();
    });

    overlay.setOpacity(0);
    root.getChildren().add(overlay);
    FadeTransition fadeIn = new FadeTransition(Duration.millis(200), overlay);
    fadeIn.setFromValue(0);
    fadeIn.setToValue(1);
    fadeIn.play();
  }

  // =========================================================================
  // OVERLAY DE INSPETOR DA ESTRUTURA DE CONTROLE P2P (ED PRIMARIA + SECUNDARIA)
  // =========================================================================
  private void showEstruturaP2POverlay() {
    if (noP2P == null || eu == null) return;

    VBox box = new VBox(14);
    box.setAlignment(Pos.CENTER);
    box.setMaxSize(580, 480);
    box.setStyle(
        "-fx-background-color: #232d0f;"
            + "-fx-border-color: #8a9b3a; -fx-border-width: 2px;"
            + "-fx-background-radius: 14px; -fx-border-radius: 14px;"
            + "-fx-padding: 24px;"
            + "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.55), 18, 0, 0, 6);");

    Label lblTitle = new Label("\u25C8 ESTRUTURA DE CONTROLE LOCAL (P2P)");
    lblTitle.setFont(Font.font("Impact", FontWeight.BOLD, 22));
    lblTitle.setTextFill(Color.web("#c9d873"));

    String relatorioInicial = noP2P.getEstrutura().formatarRelatorio(eu);
    System.out.println("\n================ ESTRUTURA DE CONTROLE LOCAL ================\n"
        + relatorioInicial
        + "=============================================================\n");

    TextArea txtEstrutura = new TextArea(relatorioInicial);
    txtEstrutura.setEditable(false);
    txtEstrutura.setWrapText(false);
    txtEstrutura.setPrefHeight(310);
    txtEstrutura.setFont(Font.font("Consolas", 12.5));
    txtEstrutura.setStyle(
        "-fx-control-inner-background: #161d09; -fx-text-fill: #d8e87d; "
            + "-fx-border-color: #5b6623; -fx-border-radius: 8px; -fx-background-radius: 8px;");

    HBox buttons = new HBox(12);
    buttons.setAlignment(Pos.CENTER);

    Button btnAtualizar = new Button("Atualizar");
    btnAtualizar.getStyleClass().add("btn-eden");
    btnAtualizar.setOnAction(e -> {
      if (noP2P != null && eu != null) {
        String r = noP2P.getEstrutura().formatarRelatorio(eu);
        txtEstrutura.setText(r);
        atualizarIndicadorP2P();
        System.out.println("\n================ ESTRUTURA DE CONTROLE LOCAL ================\n"
            + r + "=============================================================\n");
      }
    });

    Button btnFechar = new Button("Fechar");
    btnFechar.setStyle(
        "-fx-background-color: rgba(70, 85, 28, 0.5); -fx-text-fill: #c9d873; -fx-background-radius: 20px; -fx-border-color: #5b6623; -fx-border-radius: 20px; -fx-border-width: 1px; -fx-padding: 8px 20px; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

    buttons.getChildren().addAll(btnAtualizar, btnFechar);
    box.getChildren().addAll(lblTitle, txtEstrutura, buttons);

    StackPane overlay = new StackPane(box);
    overlay.setStyle("-fx-background-color: rgba(15, 20, 5, 0.72);");

    btnFechar.setOnAction(e -> {
      FadeTransition fadeOut = new FadeTransition(Duration.millis(180), overlay);
      fadeOut.setFromValue(1);
      fadeOut.setToValue(0);
      fadeOut.setOnFinished(ev -> root.getChildren().remove(overlay));
      fadeOut.play();
    });

    overlay.setOpacity(0);
    root.getChildren().add(overlay);
    FadeTransition fadeIn = new FadeTransition(Duration.millis(180), overlay);
    fadeIn.setFromValue(0);
    fadeIn.setToValue(1);
    fadeIn.play();
  }

  // =========================================================================
  // CALLBACKS DO PEER LISTENER (NoP2P -> GUI)
  // =========================================================================

  @Override
  public void onMessageReceived(String idMensagem, String destino, MembroInfo remetente, String mensagem,
      boolean isPrivate, boolean isVisualizacaoUnica) {
    Platform.runLater(() -> {
      String chatId;
      boolean ehPrivado = isPrivate || (destino != null && destino.trim().startsWith("@"));
      if (ehPrivado) {
        String nomeRemetente = remetente.getNome();
        if (nomeRemetente != null && nomeRemetente.startsWith("@")) {
          nomeRemetente = nomeRemetente.substring(1);
        }
        chatId = "[PVT] " + nomeRemetente;
        if (!masterUsersData.contains(nomeRemetente)) {
          masterUsersData.add(nomeRemetente);
        }
      } else {
        chatId = destino;
        if (chatId != null && !chatId.trim().isEmpty() && !chatId.startsWith("@")) {
          if (!masterGroupData.contains(chatId)) {
            masterGroupData.add(chatId);
          }
          knownGroupMembers.putIfAbsent(chatId, new HashSet<>());
          knownGroupMembers.get(chatId).add(remetente.getNome());
        }
      }

      if (chatId != null && !chatId.trim().isEmpty()) {
        addChatBubble(chatId, remetente.getNome(), mensagem, false, ehPrivado, false, idMensagem, isVisualizacaoUnica);

        if (!isVisualizacaoUnica) {
          if (chatId.equals(currentChat) && idMensagem != null && noP2P != null) {
            String destinoConfirm = ehPrivado ? ("@" + eu.getNome()) : chatId;
            noP2P.enviarConfirmLeitura(idMensagem, remetente.getNome(), destinoConfirm);
          } else if (idMensagem != null && !mensagem.startsWith("~")) {
            unreadMessageIds.putIfAbsent(chatId, new ArrayList<>());
            unreadMessageIds.get(chatId).add(new MessageConfirmTask(idMensagem, remetente.getNome(), ehPrivado));
          }
        }

        if (!chatId.equals(currentChat)) {
          unreadCounts.put(chatId, unreadCounts.getOrDefault(chatId, 0) + 1);
          if (ehPrivado)
            onlineUsersList.refresh();
          else
            groupList.refresh();
        }
      }
    });
  }

  @Override
  public void onEstruturaAtualizada() {
    Platform.runLater(this::sincronizarListasComEstrutura);
  }

  @Override
  public void onEventoGrupo(String nomeGrupo, String mensagemSistema) {
    Platform.runLater(() -> {
      if (nomeGrupo != null && mensagemSistema != null) {
        addChatBubble(nomeGrupo, "SYSTEM", mensagemSistema, false, false, true);
      }
    });
  }

  @Override
  public void onTickReceived(String idMensagem, int status, String nomeConfirmou) {
    Platform.runLater(() -> {
      if (idMensagem == null)
        return;
      Label lblTick = messageTickLabels.get(idMensagem);
      if (lblTick == null)
        return;

      int currentStatus = messageStatusMap.getOrDefault(idMensagem, 0);

      if (status == -1) {
        messageStatusMap.put(idMensagem, -1);
        lblTick.setText(" \u2715");
        lblTick.setStyle("-fx-text-fill: #ff3344; -fx-font-weight: bold;");
        return;
      }

      if (status > currentStatus) {
        messageStatusMap.put(idMensagem, status);
        if (status == 1) {
          lblTick.setText(" \u2713");
          lblTick.setStyle("-fx-text-fill: #8a9b3a; -fx-font-weight: bold;");
        } else if (status == 2) {
          lblTick.setText(" \u2713\u2713");
          lblTick.setStyle("-fx-text-fill: #c9d873; -fx-font-weight: bold;");
        } else if (status >= 3) {
          lblTick.setText(" \u2713\u2713");
          lblTick.setStyle("-fx-text-fill: #00ff66; -fx-font-weight: bold; -fx-effect: dropshadow(gaussian, rgba(0,255,102,0.7), 6, 0.5, 0, 0);");
        }
      }
    });
  }

  /**
   * Notifica todos os peers da saida graciosa ({@code PEER_SAIU}) e encerra os sockets locais.
   */
  public synchronized void desconectarLimpo() {
    if (eu != null && eu.getNome() != null && !eu.getNome().trim().isEmpty()) {
      this.ultimoCodinome = eu.getNome().trim();
    }
    if (stagePrincipal != null) {
      Platform.runLater(() -> stagePrincipal.setTitle("E.D.E.N. P2P - Sistema de Comunicacao Interno"));
    }
    if (noP2P != null) {
      noP2P.encerrar(true);
      noP2P = null;
    }
    eu = null;
    currentChat = null;
    Runnable limparEstadoUi = () -> {
      try {
        chatHistories.clear();
        unreadCounts.clear();
        knownGroupMembers.clear();
        meusBloqueados.clear();
        masterGroupData.clear();
        masterUsersData.clear();
      } catch (Exception ignored) {
      }
    };
    try {
      if (Platform.isFxApplicationThread()) {
        limparEstadoUi.run();
      } else {
        Platform.runLater(limparEstadoUi);
      }
    } catch (Exception ignored) {
    }
  }

  /**
   * Hook de ciclo de vida JavaFX invocado no fechamento da janela principal.
   */
  @Override
  public void stop() {
    desconectarLimpo();
    System.exit(0);
  }
}
