package ui;

import benchmark.BookingBenchmark;
import benchmark.FlightBenchmark;
import benchmark.SortBenchmark;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Tab 4: selects dataset size N (1,000 / 10,000 / 50,000), runs FlightBenchmark (AVL),
 * BookingBenchmark (HashMap/Heap), and SortBenchmark (Merge/Quick/Heap vs Insertion) sequentially
 * on a background SwingWorker thread so the GUI remains responsive and CPU timings stay accurate.
 */
@SuppressWarnings("serial")
public class BenchmarkPanel extends JPanel {
    private static final String[] GROUPS = {
            "Flight & Route (AVL Tree)",
            "Booking & Waitlist (HashMap / Heap)",
            "Sorting (Merge / Quick / Heap)"
    };

    private final JComboBox<Integer> sizeBox = new JComboBox<>(new Integer[]{1000, 10000, 50000});
    private final JButton runBtn = new JButton("Run Benchmark");
    private final JLabel status = new JLabel("Choose N and click Run. 'Baseline' uses basic structures/algorithms (ArrayList, Insertion Sort).");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Module", "Measurement", "Custom DSA (ms)", "Baseline (ms)", "Speedup"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private boolean warmedUp;

    public BenchmarkPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.add(new JLabel("Dataset size N:"));
        top.add(sizeBox);
        top.add(runBtn);
        add(top, BorderLayout.NORTH);

        JTable table = new JTable(model);
        table.setRowHeight(24);
        table.getColumnModel().getColumn(0).setPreferredWidth(210);
        table.getColumnModel().getColumn(1).setPreferredWidth(290);
        alignNumbersRight(table);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        runBtn.addActionListener(e -> run((Integer) sizeBox.getSelectedItem()));
    }

    private static void alignNumbersRight(JTable t) {
        javax.swing.table.DefaultTableCellRenderer right = new javax.swing.table.DefaultTableCellRenderer();
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        for (int c = 2; c < 5; c++) t.getColumnModel().getColumn(c).setCellRenderer(right);
    }

    private void run(int n) {
        runBtn.setEnabled(false);
        sizeBox.setEnabled(false);
        model.setRowCount(0);
        boolean warm = !warmedUp;
        new SwingWorker<List<Object[]>, String>() {
            @Override protected List<Object[]> doInBackground() {
                if (warm) {   // one-time JIT warm-up so first-run timings are not skewed
                    publish("Warming up JIT compiler...");
                    FlightBenchmark.run(1000); BookingBenchmark.run(1000); SortBenchmark.run(1000);
                }
                List<Object[]> out = new ArrayList<>();
                publish("Running FlightBenchmark (AVL Tree vs ArrayList)...");
                add(out, GROUPS[0], FlightBenchmark.run(n));
                publish("Running BookingBenchmark (CustomHashMap & WaitlistMinHeap vs ArrayList)...");
                add(out, GROUPS[1], BookingBenchmark.run(n));
                publish("Running SortBenchmark (Insertion Sort may take a few seconds at large N)...");
                add(out, GROUPS[2], SortBenchmark.run(n));
                return out;
            }
            private void add(List<Object[]> out, String group, List<String[]> rows) {
                for (String[] r : rows) out.add(new Object[]{group, r[0], r[1], r[2], r[3]});
            }
            @Override protected void process(List<String> chunks) { status.setText(chunks.get(chunks.size() - 1)); }
            @Override protected void done() {
                try {
                    for (Object[] r : get()) model.addRow(r);
                    warmedUp = true;
                    status.setText("Done for N = " + n + ". Speedup = Baseline / Custom DSA (>1x means Custom DSA is faster).");
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    status.setText("Benchmark error: " + c);
                } finally {
                    runBtn.setEnabled(true);
                    sizeBox.setEnabled(true);
                }
            }
        }.execute();
    }
}