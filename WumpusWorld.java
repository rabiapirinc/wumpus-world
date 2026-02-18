
package wumpusworld;

import java.util.*;

public class WumpusWorld {
    public static final int SIZE = 4;

    public static void main(String[] args) {
        System.out.println("=== WUMPUS WORLD ===\n");
        World world = new World();
        Agent agent = new Agent(world);

        for (int i = 1; i <= 50; i++) {
            System.out.println("------ ADIM " + i + " ------");
            int dispX = agent.getCol() + 1;
            int dispY = SIZE - agent.getRow();
            
            System.out.println("KONUM (X,Y): (" + dispX + "," + dispY + ") | PUAN: " + agent.getScore());
            world.displayGrid(agent.getRow(), agent.getCol());
           
            agent.perceiveAndInfer();
            agent.printKnowledgeBase(); 

            if (agent.isCarryingGold() && agent.getRow() == 3 && agent.getCol() == 0) {
                
                System.out.println("\n************************************************");
                System.out.println("*** ZAFER! ALTIN ALINDI VE EVE DONULDU!     ***");
                System.out.println("*** FINAL PUANI: " + agent.getScore() + " ***");
                System.out.println("************************************************");
                break;
            }

            agent.moveWithInformedPath();
            System.out.println("--------------------------------\n");
            try { Thread.sleep(500); } catch (Exception e) {}
        }
    }
}

class Cell {
    boolean hasWumpus = false, hasPit = false, hasGold = false;
}

class World {
    Cell[][] grid = new Cell[4][4];
    boolean isWumpusAlive = true;

    public World() {
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++)
                grid[i][j] = new Cell();

        grid[1][0].hasWumpus = true; // (1,3) Wumpus
        grid[1][1].hasGold = true;   // (2,3) Gold
        grid[3][2].hasPit = true;    // (3,1) Pit
        grid[1][2].hasPit = true;    // (3,3) Pit
    }

    public List<String> getPercepts(int r, int c) {
        List<String> p = new ArrayList<>();
        int[][] dirs = {{0,1}, {0,-1}, {1,0}, {-1,0}};
        for (int[] d : dirs) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4) {
                if (grid[nr][nc].hasPit) p.add("Esinti");
                if (isWumpusAlive && grid[nr][nc].hasWumpus) p.add("Koku");
            }
        }
        if (grid[r][c].hasGold) p.add("Isilti");
        return p;
    }

    public void displayGrid(int agentR, int agentC) {
        System.out.println("  +---+---+---+---+");
        for (int i = 0; i < 4; i++) {
            System.out.print((4-i) + " |");
            for (int j = 0; j < 4; j++) {
                String s = (i == agentR && j == agentC) ? "A" : ".";
                if (grid[i][j].hasGold) s = "G";
                else if (grid[i][j].hasPit) s = "P";
                else if (grid[i][j].hasWumpus) s = isWumpusAlive ? "W" : "X"; 
                System.out.print(" " + s + " |");
            }
            System.out.println("\n  +---+---+---+---+");
        }
        System.out.println("    1   2   3   4");
    }

    public void killWumpus() {
        this.isWumpusAlive = false;
        System.out.println("  [ALGI]: KORKUNC BIR CIGLIK DUYULDU! Wumpus öldü.");
    }
}

class Agent {
    private int r = 3, c = 0, score = 0; 
    private boolean carryingGold = false, hasArrow = true;
    private World world;
    private Map<String, Boolean> KB_Wumpus = new HashMap<>(), KB_Pit = new HashMap<>();    
    private Set<String> visited = new HashSet<>(), safeCells = new HashSet<>();
    private List<String> currentPath = new ArrayList<>();
    private Map<String, List<String>> pastPercepts = new HashMap<>(); 
    private String wumpusLocation = null; 

    public Agent(World world) { 
        this.world = world; 
        visited.add("3,0"); safeCells.add("3,0");
        KB_Wumpus.put("3,0", false); KB_Pit.put("3,0", false);
    }

    public void perceiveAndInfer() {
        List<String> percepts = world.getPercepts(r, c);
        pastPercepts.put(r + "," + c, percepts); 
        System.out.println("ALGILAR: " + percepts);

        if (percepts.contains("Isilti") && !carryingGold) {
            System.out.println("  [EYLEM]: Altin alindi!  +1000 puan");
            
            updateScore(1000);
            
            carryingGold = true; currentPath.clear();
        }

        int[][] dirs = {{0,1}, {0,-1}, {1,0}, {-1,0}};
        
        if (!percepts.contains("Koku")) {
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4) KB_Wumpus.put(nr + "," + nc, false);
            }
        }
        if (!percepts.contains("Esinti")) {
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4) KB_Pit.put(nr + "," + nc, false);
            }
        }

        updateSafeMap();
        reEvaluateAllPastKnowledge();
        reportSuspects(percepts, dirs);

        if (hasArrow && wumpusLocation != null && isInLineOfSight()) {
            if (carryingGold) {
                System.out.println("  [KARAR]: Altin bende. Ok firlatmak yerine (-10 puan kaybetmemek icin) cikisa gidiyorum.");
            } else {
                System.out.println("  [KARAR]: Wumpus yolumun uzerinde saptandi. Gorus hatti saglandigi icin oku firlatiyorum.");
                shootArrow();
            }
        }
    }

    private void reportSuspects(List<String> percepts, int[][] dirs) {
        if (percepts.contains("Koku") && wumpusLocation == null) {
            System.out.print("  [CIKARIM]: Koku var. KB elemesi sonrasi olasi Wumpus: ");
            printSuspectList(dirs, KB_Wumpus);
        }
        if (percepts.contains("Esinti")) {
            System.out.print("  [CIKARIM]: Esinti var. KB elemesi sonrasi olasi Cukur: ");
            printSuspectList(dirs, KB_Pit);
        }
    }

    private void printSuspectList(int[][] dirs, Map<String, Boolean> kbMap) {
        List<String> suspects = new ArrayList<>();
        for (int[] d : dirs) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4) {
                String key = nr + "," + nc;
                if (kbMap.getOrDefault(key, true)) suspects.add(formatCoord(key));
            }
        }
        System.out.println(suspects);
    }

    private void reEvaluateAllPastKnowledge() {
        for (String pos : pastPercepts.keySet()) {
            List<String> p = pastPercepts.get(pos);
            int pr = Integer.parseInt(pos.split(",")[0]), pc = Integer.parseInt(pos.split(",")[1]);
            if (p.contains("Koku") && wumpusLocation == null) inferTarget(pr, pc, KB_Wumpus, "Wumpus");
            if (p.contains("Esinti")) inferTarget(pr, pc, KB_Pit, "Cukur");
        }
        updateSafeMap();
    }

    private void inferTarget(int row, int col, Map<String, Boolean> kbMap, String label) {
        int[][] dirs = {{0,1}, {0,-1}, {1,0}, {-1,0}};
        List<String> candidates = new ArrayList<>();
        for (int[] d : dirs) {
            int nr = row + d[0], nc = col + d[1];
            if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4 && kbMap.getOrDefault(nr + "," + nc, true)) 
                candidates.add(nr + "," + nc);
        }
        if (candidates.size() == 1) {
            String key = candidates.get(0);
            if (kbMap.get(key) == null || kbMap.get(key) != true) {
                kbMap.put(key, true);
                if (label.equals("Wumpus")) {
                    wumpusLocation = key;
                    markOthersFalse(key, KB_Wumpus);
                    System.out.println("  [KESINLESTI]: Wumpus yeri ispatlandi: " + formatCoord(key));
                } else {
                    System.out.println("  [KESINLESTI]: Cukur yeri ispatlandi: " + formatCoord(key));
                }
            }
        }
    }

    private void markOthersFalse(String key, Map<String, Boolean> map) {
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++)
                if (! (i + "," + j).equals(key)) map.put(i + "," + j, false);
    }

    private boolean isInLineOfSight() {
        int wRow = Integer.parseInt(wumpusLocation.split(",")[0]);
        int wCol = Integer.parseInt(wumpusLocation.split(",")[1]);
        return (this.r == wRow || this.c == wCol);
    }

    private void shootArrow() {
        updateScore(-10);
        world.killWumpus();
        hasArrow = false;
        KB_Wumpus.put(wumpusLocation, false); 
        updateSafeMap();
    }

    private void updateSafeMap() {
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                String key = i + "," + j;
                if (KB_Wumpus.getOrDefault(key, true) == false && KB_Pit.getOrDefault(key, true) == false)
                    safeCells.add(key);
            }
        }
    }

    public void printKnowledgeBase() {
        System.out.println("  >> BILGI TABANI (KB) DURUMU <<");
        System.out.print("  Kesin Guvenli : ");
        for(String s : safeCells) System.out.print(formatCoord(s) + " ");
        
        System.out.print("\n  Kesin Cukurlar: ");
        for(String k : KB_Pit.keySet()) if(KB_Pit.get(k)) System.out.print(formatCoord(k) + " ");
        
        System.out.print("\n  Kesin Wumpus  : ");
        for(String k : KB_Wumpus.keySet()) if(KB_Wumpus.get(k)) System.out.print(formatCoord(k) + " ");
        
        System.out.println("\n  Ok Durumu     : " + (hasArrow ? "Var" : "Kullanildi"));
    }

    public void moveWithInformedPath() {
        updateScore(-1);
        if (currentPath.isEmpty()) {
            String target = null;
            if (carryingGold) {
                System.out.println("  [KARAR]: Hedefim altini eve goturmek. (1,1) karesine geri donuyorum.");
                target = "3,0";
            } else {
                for (String s : safeCells) if (!visited.contains(s)) { target = s; break; }
                if (target == null) {
                    System.out.println("  [KARAR]: Yeni guvenli kesif alani kalmadi. (1,1) karesine geri donuyorum.");
                    target = "3,0";
                } else {
                    System.out.println("  [KARAR]: Yeni bir guvenli alan saptandi. " + formatCoord(target) + " karesine yoneliyorum.");
                    target = target;
                }
            }
            planPathTo(target);
        }
        if (!currentPath.isEmpty()) {
            String next = currentPath.remove(0);
            r = Integer.parseInt(next.split(",")[0]); c = Integer.parseInt(next.split(",")[1]);
            visited.add(r + "," + c);
            System.out.println("  [EYLEM]: " + formatCoord(r + "," + c) + " karesine adim atildi.");
        }
    }

    private void planPathTo(String target) {
        Queue<List<String>> q = new LinkedList<>();
        q.add(new ArrayList<>(Collections.singletonList(r + "," + c)));
        Set<String> v = new HashSet<>(); v.add(r + "," + c);
        while (!q.isEmpty()) {
            List<String> path = q.poll();
            String last = path.get(path.size()-1);
            if (last.equals(target)) { path.remove(0); currentPath = path; return; }
            int[][] dirs = {{0,1}, {0,-1}, {1,0}, {-1,0}};
            for (int[] d : dirs) {
                int nr = Integer.parseInt(last.split(",")[0]) + d[0], nc = Integer.parseInt(last.split(",")[1]) + d[1];
                String n = nr + "," + nc;
                if (nr >= 0 && nr < 4 && nc >= 0 && nc < 4 && safeCells.contains(n) && !v.contains(n)) {
                    v.add(n); List<String> np = new ArrayList<>(path); np.add(n); q.add(np);
                }
            }
        }
    }

    private String formatCoord(String key) {
        int kr = Integer.parseInt(key.split(",")[0]);
        int kc = Integer.parseInt(key.split(",")[1]);
        return "(" + (kc + 1) + "," + (4 - kr) + ")";
    }

    public int getScore() { return score; }
    public void updateScore(int s) { score += s; }
    public int getRow() { return r; }
    public int getCol() { return c; }
    public boolean isCarryingGold() { return carryingGold; }
}
