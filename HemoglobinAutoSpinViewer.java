import java.awt.*;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

public class HemoglobinAutoSpinViewer extends JPanel {

    // ---------- Simple data classes ----------

    static class Atom {
        String label;   // e.g. "Fe", "N", "C", "P"
        double x, y, z; // 3D coordinates

        Atom(String label, double x, double y, double z) {
            this.label = label;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    static class Bond {
        int a1, a2; // atom indices
        int order;  // 1 = single, 2 = double (we'll use mostly single)

        Bond(int a1, int a2, int order) {
            this.a1 = a1;
            this.a2 = a2;
            this.order = order;
        }
    }

    // ---------- Molecule storage ----------

    private List<Atom> atoms = new ArrayList<Atom>();
    private List<Bond> bonds = new ArrayList<Bond>();

    // rotation (auto-updated)
    private volatile double angleX = Math.toRadians(25);
    private volatile double angleY = Math.toRadians(-35);

    // animation thread
    private Thread animator;

    public HemoglobinAutoSpinViewer() {
        setBackground(Color.white);
        buildHemoglobinSchematic();
        startAnimationThread();
    }

    // ---------- Build a schematic hemoglobin unit ----------
    //
    // We show one heme group + a "globin shell":
    // - Central Fe
    // - 4 N atoms arranged in a square (porphyrin core)
    // - 16 ring carbons (porphyrin)
    // - A handful of "P" pseudo-atoms around it to suggest the protein
    //
    private void buildHemoglobinSchematic() {
        atoms.clear();
        bonds.clear();

        // Central iron
        atoms.add(new Atom("Fe", 0.0, 0.0, 0.0)); // 0

        // 4 nitrogens around Fe (porphyrin core)
        double rN = 0.8;
        atoms.add(new Atom("N",  rN,  0.0,  0.0)); // 1
        atoms.add(new Atom("N",  0.0,  rN,  0.0)); // 2
        atoms.add(new Atom("N", -rN,  0.0,  0.0)); // 3
        atoms.add(new Atom("N",  0.0, -rN,  0.0)); // 4

        // Fe–N bonds
        bonds.add(new Bond(0, 1, 1));
        bonds.add(new Bond(0, 2, 1));
        bonds.add(new Bond(0, 3, 1));
        bonds.add(new Bond(0, 4, 1));

        // Porphyrin carbon ring (square-ish / circular)
        double rC = 1.6;
        int baseIndexC = atoms.size();
        int numC = 16;
        for (int i = 0; i < numC; i++) {
            double theta = 2.0 * Math.PI * i / numC;
            double x = rC * Math.cos(theta);
            double y = rC * Math.sin(theta);
            double z = 0.15 * Math.sin(2.0 * theta); // slight ripple
            atoms.add(new Atom("C", x, y, z));
        }

        // Bonds between ring carbons
        for (int i = 0; i < numC; i++) {
            int a = baseIndexC + i;
            int b = baseIndexC + ((i + 1) % numC);
            // alternate single / double for aromatic flavor
            int order = (i % 2 == 0) ? 2 : 1;
            bonds.add(new Bond(a, b, order));
        }

        // Connect some ring carbons to the N atoms
        bonds.add(new Bond(1, baseIndexC + 1, 1));
        bonds.add(new Bond(2, baseIndexC + 5, 1));
        bonds.add(new Bond(3, baseIndexC + 9, 1));
        bonds.add(new Bond(4, baseIndexC + 13,1));

        // Axial ligand (e.g., proximal histidine N) above Fe
        atoms.add(new Atom("N", 0.0, -0.1, 1.4)); // pseudo axial ligand N (index?)
        int axialNIndex = atoms.size() - 1;
        bonds.add(new Bond(0, axialNIndex, 1));

        // Simple "O2" bound (distal side) - just O-O slightly off-axis
        atoms.add(new Atom("O", 0.6, 0.0, -1.3)); // O1
        atoms.add(new Atom("O", 1.2, 0.0, -1.5)); // O2
        int o1 = atoms.size() - 2;
        int o2 = atoms.size() - 1;
        bonds.add(new Bond(0, o1, 1)); // Fe-O
        bonds.add(new Bond(o1, o2, 2)); // O=O

        // "Globin shell": a ring of pseudo-atoms around the heme
        // labeled "P" for protein
        double rP = 3.5;
        int numP = 12;
        for (int i = 0; i < numP; i++) {
            double theta = 2.0 * Math.PI * i / numP;
            double x = rP * Math.cos(theta);
            double y = rP * Math.sin(theta);
            double z = 0.8 * Math.sin(theta);
            atoms.add(new Atom("P", x, y, z));
        }
        int baseIndexP = atoms.size() - numP;
        // connect protein pseudo-atoms into a loop
        for (int i = 0; i < numP; i++) {
            int a = baseIndexP + i;
            int b = baseIndexP + ((i + 1) % numP);
            bonds.add(new Bond(a, b, 1));
        }
    }

    // ---------- Animation thread (auto-spin only) ----------

    private void startAnimationThread() {
        animator = new Thread(new Runnable() {
            public void run() {
                try {
                    while (true) {
                        angleY += 0.01;  // main spin
                        angleX += 0.003; // gentle wobble
                        repaint();
                        Thread.sleep(30); // ~33 FPS
                    }
                } catch (InterruptedException e) {
                    // exit safely
                }
            }
        });
        animator.setDaemon(true);
        animator.start();
    }

    // ---------- Rendering ----------

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (atoms.isEmpty()) return;

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();

        double cx = w / 2.0;
        double cy = h / 2.0;
        double scale = Math.min(w, h) / 6.0; // zoom for mid-size structure

        int n = atoms.size();
        double[] px = new double[n];
        double[] py = new double[n];

        double localAngleX = angleX;
        double localAngleY = angleY;

        // Rotate & project
        for (int i = 0; i < n; i++) {
            Atom a = atoms.get(i);
            double x = a.x;
            double y = a.y;
            double z = a.z;

            // rotate around X
            double cosX = Math.cos(localAngleX);
            double sinX = Math.sin(localAngleX);
            double y1 = y * cosX - z * sinX;
            double z1 = y * sinX + z * cosX;

            // rotate around Y
            double cosY = Math.cos(localAngleY);
            double sinY = Math.sin(localAngleY);
            double x2 = x * cosY + z1 * sinY;
            // depth (z2) is ignored for now
            // double z2 = -x * sinY + z1 * cosY;

            px[i] = cx + x2 * scale;
            py[i] = cy - y1 * scale;
        }

        // Draw bonds
        for (int i = 0; i < bonds.size(); i++) {
            Bond b = bonds.get(i);
            int a1 = b.a1;
            int a2 = b.a2;
            if (b.order == 1) {
                g2.setStroke(new BasicStroke(2f));
                drawBondLine(g2, px[a1], py[a1], px[a2], py[a2], false);
            } else {
                g2.setStroke(new BasicStroke(2f));
                drawBondLine(g2, px[a1], py[a1], px[a2], py[a2], true);
            }
        }

        // Draw atoms
        for (int i = 0; i < n; i++) {
            Atom a = atoms.get(i);

            // colors by label
            if ("Fe".equals(a.label)) {
                g2.setColor(new Color(178, 34, 34));   // Fe = dark red
            } else if ("N".equals(a.label)) {
                g2.setColor(new Color(0, 0, 180));     // N = blue
            } else if ("O".equals(a.label)) {
                g2.setColor(new Color(200, 0, 0));     // O = bright red
            } else if ("C".equals(a.label)) {
                g2.setColor(new Color(60, 60, 60));    // C = gray
            } else if ("P".equals(a.label)) {
                g2.setColor(new Color(46, 139, 87));   // Pseudo protein = green
            } else {
                g2.setColor(Color.black);
            }

            int r;
            if ("Fe".equals(a.label))      r = 12;
            else if ("O".equals(a.label)) r = 9;
            else if ("N".equals(a.label)) r = 9;
            else if ("C".equals(a.label)) r = 8;
            else if ("P".equals(a.label)) r = 7;
            else                          r = 7;

            int x = (int) Math.round(px[i]) - r;
            int y = (int) Math.round(py[i]) - r;
            g2.fillOval(x, y, 2 * r, 2 * r);

            // element label
            g2.setColor(Color.white);
            g2.setFont(g2.getFont().deriveFont(Font.BOLD, 10f));
            String label = a.label;
            int sw = g2.getFontMetrics().stringWidth(label);
            int sh = g2.getFontMetrics().getAscent();
            g2.drawString(label,
                (int) Math.round(px[i]) - sw / 2,
                (int) Math.round(py[i]) + sh / 2 - 2);
        }

        // Caption
        g2.setColor(Color.black);
        g2.setFont(g2.getFont().deriveFont(Font.PLAIN, 14f));
        g2.drawString("Hemoglobin (heme + globin shell, schematic) - auto spin (no input)",
                      10, 20);
    }

    // Draw single or double bond
    private void drawBondLine(Graphics2D g2,
                              double x1, double y1, double x2, double y2,
                              boolean doubleBond) {
        g2.setColor(Color.black);
        if (!doubleBond) {
            g2.drawLine((int) Math.round(x1), (int) Math.round(y1),
                        (int) Math.round(x2), (int) Math.round(y2));
        } else {
            double dx = x2 - x1;
            double dy = y2 - y1;
            double len = Math.sqrt(dx * dx + dy * dy);
            if (len == 0) {
                g2.drawLine((int) Math.round(x1), (int) Math.round(y1),
                            (int) Math.round(x2), (int) Math.round(y2));
                return;
            }
            double off = 3.0;
            double ox = -dy / len * off;
            double oy =  dx / len * off;

            int xa1 = (int) Math.round(x1 + ox);
            int ya1 = (int) Math.round(y1 + oy);
            int xa2 = (int) Math.round(x2 + ox);
            int ya2 = (int) Math.round(y2 + oy);

            int xb1 = (int) Math.round(x1 - ox);
            int yb1 = (int) Math.round(y1 - oy);
            int xb2 = (int) Math.round(x2 - ox);
            int yb2 = (int) Math.round(y2 - oy);

            g2.drawLine(xa1, ya1, xa2, ya2);
            g2.drawLine(xb1, yb1, xb2, yb2);
        }
    }

    // ---------- Main ----------

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                JFrame f = new JFrame("Hemoglobin Heme (schematic) - Auto Spin (Java 7)");
                f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                HemoglobinAutoSpinViewer viewer = new HemoglobinAutoSpinViewer();
                f.setContentPane(viewer);
                f.setSize(900, 700);
                f.setLocationRelativeTo(null);
                f.setVisible(true);
            }
        });
    }
}