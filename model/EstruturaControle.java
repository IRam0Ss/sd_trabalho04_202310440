/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: EstruturaControle
* Funcao.............: Estrutura de controle completa replicada em CADA peer:
*                      - ED Primaria: grupos ativos
*                      - ED Secundaria: membros de cada grupo (nome, IP, porta)
*                      - Peers ativos na rede e tabela de bloqueios mutuos
*****************************************************************/

package model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * Replica local completa da estrutura de controle da rede P2P.
 * Todas as operacoes sao thread-safe ({@code synchronized}) e idempotentes.
 */
public class EstruturaControle implements Serializable {

  private static final long serialVersionUID = 1L;

  private final Map<String, MembroInfo> peersAtivos = new LinkedHashMap<>();
  private final Map<String, GrupoInfo> grupos = new LinkedHashMap<>();
  private final Map<String, Set<String>> bloqueios = new HashMap<>();

  public synchronized boolean existePeer(String nome) {
    return peersAtivos.containsKey(MembroInfo.normalizar(nome));
  }

  public synchronized MembroInfo buscarPeer(String nome) {
    MembroInfo m = peersAtivos.get(MembroInfo.normalizar(nome));
    return (m != null) ? m.copiar() : null;
  }

  /**
   * Registra ou atualiza um peer na tabela global (idempotente).
   *
   * @param info Informacoes de contato do peer (nome, IP e porta).
   * @return {@code true} se o peer ainda nao estava registrado.
   */
  public synchronized boolean registrarPeer(MembroInfo info) {
    if (info == null || info.getNome().isEmpty())
      return false;
    String k = MembroInfo.normalizar(info.getNome());
    boolean novo = !peersAtivos.containsKey(k);
    peersAtivos.put(k, info.copiar());
    return novo;
  }

  /**
   * Remove um peer da rede e de todos os grupos (removendo grupos que ficarem
   * vazios).
   *
   * @param nomePeer Nome do peer a ser removido.
   * @return {@code true} se houve alguma alteracao na estrutura local.
   */
  public synchronized boolean removerPeer(String nomePeer) {
    if (nomePeer == null || nomePeer.trim().isEmpty())
      return false;
    String k = MembroInfo.normalizar(nomePeer);
    boolean removido = (peersAtivos.remove(k) != null);

    List<String> vazios = new ArrayList<>();
    for (Map.Entry<String, GrupoInfo> e : grupos.entrySet()) {
      if (e.getValue().removerMembro(nomePeer)) {
        removido = true;
      }
      if (e.getValue().isVazio()) {
        vazios.add(e.getKey());
      }
    }
    for (String gKey : vazios) {
      grupos.remove(gKey);
    }
    return removido;
  }

  /**
   * Cria um grupo (se nao existir) e adiciona o criador como membro
   * (idempotente).
   *
   * @param nomeGrupo Nome do grupo a ser criado.
   * @param criador   Informacoes de contato do peer criador.
   * @return {@code true} se o grupo foi criado agora; {@code false} se ja
   *         existia.
   */
  public synchronized boolean criarGrupo(String nomeGrupo, MembroInfo criador) {
    if (nomeGrupo == null || nomeGrupo.trim().isEmpty() || criador == null)
      return false;
    registrarPeer(criador);
    String gKey = MembroInfo.normalizar(nomeGrupo);
    GrupoInfo g = grupos.get(gKey);
    boolean criadoAgora = false;
    if (g == null) {
      g = new GrupoInfo(nomeGrupo.trim());
      grupos.put(gKey, g);
      criadoAgora = true;
    }
    g.adicionarMembro(criador);
    return criadoAgora;
  }

  /**
   * Adiciona um membro a um grupo (cria o grupo se nao existir; idempotente).
   *
   * @param nomeGrupo Nome do grupo de destino.
   * @param membro    Informacoes de contato do peer que esta entrando.
   * @return {@code true} se o membro foi adicionado agora; {@code false} se ja
   *         pertencia ao grupo.
   */
  public synchronized boolean entrarGrupo(String nomeGrupo, MembroInfo membro) {
    if (nomeGrupo == null || nomeGrupo.trim().isEmpty() || membro == null)
      return false;
    registrarPeer(membro);
    String gKey = MembroInfo.normalizar(nomeGrupo);
    GrupoInfo g = grupos.computeIfAbsent(gKey, k -> new GrupoInfo(nomeGrupo.trim()));
    return g.adicionarMembro(membro);
  }

  /**
   * Remove um membro de um grupo; se o grupo ficar vazio, exclui o grupo.
   *
   * @param nomeGrupo  Nome do grupo.
   * @param nomeMembro Nome do membro a ser removido.
   * @return {@code true} se o membro foi removido do grupo.
   */
  public synchronized boolean sairGrupo(String nomeGrupo, String nomeMembro) {
    if (nomeGrupo == null || nomeMembro == null)
      return false;
    String gKey = MembroInfo.normalizar(nomeGrupo);
    GrupoInfo g = grupos.get(gKey);
    if (g == null)
      return false;
    boolean saiu = g.removerMembro(nomeMembro);
    if (g.isVazio()) {
      grupos.remove(gKey);
    }
    return saiu;
  }

  public synchronized boolean isMembro(String nomeGrupo, String nomeMembro) {
    GrupoInfo g = grupos.get(MembroInfo.normalizar(nomeGrupo));
    return g != null && g.contemMembro(nomeMembro);
  }

  public synchronized List<MembroInfo> listarMembrosGrupo(String nomeGrupo) {
    GrupoInfo g = grupos.get(MembroInfo.normalizar(nomeGrupo));
    return (g != null) ? g.listarMembros() : Collections.emptyList();
  }

  public synchronized List<String> listarNomesGrupos() {
    List<String> lista = new ArrayList<>();
    for (GrupoInfo g : grupos.values()) {
      lista.add(g.getNomeGrupo());
    }
    Collections.sort(lista, String.CASE_INSENSITIVE_ORDER);
    return lista;
  }

  public synchronized List<String> listarGruposDoUsuario(String nomeUsuario) {
    List<String> lista = new ArrayList<>();
    for (GrupoInfo g : grupos.values()) {
      if (g.contemMembro(nomeUsuario)) {
        lista.add(g.getNomeGrupo());
      }
    }
    Collections.sort(lista, String.CASE_INSENSITIVE_ORDER);
    return lista;
  }

  public synchronized List<MembroInfo> listarPeers() {
    List<MembroInfo> lista = new ArrayList<>();
    for (MembroInfo m : peersAtivos.values()) {
      lista.add(m.copiar());
    }
    return lista;
  }

  public synchronized int contarPeers() {
    return peersAtivos.size();
  }

  public synchronized int contarGrupos() {
    return grupos.size();
  }

  public synchronized void bloquear(String origem, String alvo) {
    String o = MembroInfo.normalizar(origem);
    String a = MembroInfo.normalizar(alvo);
    if (o.isEmpty() || a.isEmpty() || o.equals(a))
      return;
    bloqueios.computeIfAbsent(o, k -> new HashSet<>()).add(a);
  }

  public synchronized void desbloquear(String origem, String alvo) {
    String o = MembroInfo.normalizar(origem);
    String a = MembroInfo.normalizar(alvo);
    Set<String> set = bloqueios.get(o);
    if (set != null) {
      set.remove(a);
      if (set.isEmpty()) {
        bloqueios.remove(o);
      }
    }
  }

  public synchronized boolean isBloqueadoMutuo(String u1, String u2) {
    String n1 = MembroInfo.normalizar(u1);
    String n2 = MembroInfo.normalizar(u2);
    boolean b1 = bloqueios.containsKey(n1) && bloqueios.get(n1).contains(n2);
    boolean b2 = bloqueios.containsKey(n2) && bloqueios.get(n2).contains(n1);
    return b1 || b2;
  }

  public synchronized EstruturaControle copiarProfundo() {
    EstruturaControle snap = new EstruturaControle();
    for (Map.Entry<String, MembroInfo> e : this.peersAtivos.entrySet()) {
      snap.peersAtivos.put(e.getKey(), e.getValue().copiar());
    }
    for (Map.Entry<String, GrupoInfo> e : this.grupos.entrySet()) {
      snap.grupos.put(e.getKey(), e.getValue().copiar());
    }
    for (Map.Entry<String, Set<String>> e : this.bloqueios.entrySet()) {
      snap.bloqueios.put(e.getKey(), new HashSet<>(e.getValue()));
    }
    return snap;
  }

  public synchronized void instalarSnapshot(EstruturaControle snap) {
    this.peersAtivos.clear();
    this.grupos.clear();
    this.bloqueios.clear();
    if (snap == null)
      return;

    for (Map.Entry<String, MembroInfo> e : snap.peersAtivos.entrySet()) {
      this.peersAtivos.put(e.getKey(), e.getValue().copiar());
    }
    for (Map.Entry<String, GrupoInfo> e : snap.grupos.entrySet()) {
      this.grupos.put(e.getKey(), e.getValue().copiar());
    }
    for (Map.Entry<String, Set<String>> e : snap.bloqueios.entrySet()) {
      this.bloqueios.put(e.getKey(), new HashSet<>(e.getValue()));
    }
  }

  /**
   * Hash CRC32 canonico e ordenado sobre toda a estrutura de controle.
   * Comprova que todas as replicas nos peers estao 100% identicas.
   *
   * @return Valor numerico CRC32 representando o estado atual da estrutura.
   */
  public synchronized long calcularHashCRC32() {
    CRC32 crc = new CRC32();

    List<String> pKeys = new ArrayList<>(peersAtivos.keySet());
    Collections.sort(pKeys);
    for (String k : pKeys) {
      MembroInfo m = peersAtivos.get(k);
      crc.update(("P:" + k + ":" + m.getIp() + ":" + m.getPorta() + ";").getBytes());
    }

    List<String> gKeys = new ArrayList<>(grupos.keySet());
    Collections.sort(gKeys);
    for (String gk : gKeys) {
      GrupoInfo g = grupos.get(gk);
      crc.update(("G:" + gk + "[").getBytes());
      List<MembroInfo> ms = g.listarMembros();
      ms.sort((a, b) -> MembroInfo.normalizar(a.getNome()).compareTo(MembroInfo.normalizar(b.getNome())));
      for (MembroInfo m : ms) {
        crc.update((MembroInfo.normalizar(m.getNome()) + "@" + m.getIp() + ":" + m.getPorta() + ",").getBytes());
      }
      crc.update("];".getBytes());
    }

    List<String> bKeys = new ArrayList<>(bloqueios.keySet());
    Collections.sort(bKeys);
    for (String bk : bKeys) {
      crc.update(("B:" + bk + "[").getBytes());
      List<String> alvos = new ArrayList<>(bloqueios.get(bk));
      Collections.sort(alvos);
      for (String a : alvos) {
        crc.update((a + ",").getBytes());
      }
      crc.update("];".getBytes());
    }

    return crc.getValue();
  }

  public synchronized String formatarRelatorio(MembroInfo eu) {
    StringBuilder sb = new StringBuilder();
    sb.append("Peer Local : ").append(eu.getNome()).append(" (").append(eu.getIp()).append(":").append(eu.getPorta())
        .append(")\n");
    sb.append(String.format("Hash CRC32 : 0x%08X  (deve ser IGUAL em todos os peers)%n", calcularHashCRC32()));
    sb.append("-------------------------------------------------------------\n");

    List<String> pKeys = new ArrayList<>(peersAtivos.keySet());
    Collections.sort(pKeys);
    sb.append("Peers Ativos na Rede (").append(pKeys.size()).append("):\n");
    for (String k : pKeys) {
      MembroInfo m = peersAtivos.get(k);
      String marca = MembroInfo.normalizar(m.getNome()).equals(MembroInfo.normalizar(eu.getNome())) ? "  <-- voce" : "";
      sb.append("  * ").append(m).append(marca).append("\n");
    }

    sb.append("-------------------------------------------------------------\n");
    List<String> gKeys = new ArrayList<>(grupos.keySet());
    Collections.sort(gKeys);
    sb.append("ED Primaria (Grupos: ").append(gKeys.size()).append(") -> ED Secundaria (Membros):\n");
    if (gKeys.isEmpty()) {
      sb.append("  (nenhum grupo criado)\n");
    } else {
      for (String gk : gKeys) {
        GrupoInfo g = grupos.get(gk);
        List<MembroInfo> ms = g.listarMembros();
        sb.append("  [").append(g.getNomeGrupo()).append("] (").append(ms.size()).append(" membro(s)):\n");
        for (MembroInfo m : ms) {
          sb.append("     -> ").append(m).append("\n");
        }
      }
    }

    if (!bloqueios.isEmpty()) {
      sb.append("-------------------------------------------------------------\n");
      sb.append("Bloqueios Replicados:\n");
      List<String> bKeys = new ArrayList<>(bloqueios.keySet());
      Collections.sort(bKeys);
      for (String bk : bKeys) {
        sb.append("  * ").append(bk).append(" bloqueou: ").append(bloqueios.get(bk)).append("\n");
      }
    }
    return sb.toString();
  }
}
