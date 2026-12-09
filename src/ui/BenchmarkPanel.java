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
 * Tab 4: chọn N (1.000 / 10.000 / 50.000), chạy lần lượt Benchmark của TV1 (AVL), TV2 (HashMap/Heap), TV3 (sắp xếp)
 * rồi hiện bảng so sánh. Chạy NỐI TIẾP (không song song) trong một luồng nền: chạy song song sẽ tranh CPU
 * và làm sai lệch số đo; chạy nền để giao diện không bị treo (insertion sort N=50.000 mất vài giây).
 */
@SuppressWarnings("serial")
public class BenchmarkPanel extends JPanel {
    private static final String[] GROUPS = {"TV1 - AVL Tree", "TV2 - HashMap / Heap", "TV3 - Sắp xếp"};

    private final JComboBox<Integer> sizeBox = new JComboBox<>(new Integer[]{1000, 10000, 50000});
    private final JButton runBtn = new JButton("Chạy Benchmark");
    private final JLabel status = new JLabel("Chọn N rồi bấm chạy. Cột 'Đối chứng' là cấu trúc/thuật toán cơ bản (ArrayList, Insertion Sort).");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Nhóm", "Phép đo", "Cấu trúc tự cài (ms)", "Đối chứng (ms)", "Tăng tốc"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private boolean warmedUp;

    public BenchmarkPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.add(new JLabel("Số chuyến bay / phần tử N:"));
        top.add(sizeBox);
        top.add(runBtn);
        add(top, BorderLayout.NORTH);

        JTable table = new JTable(model);
        table.setRowHeight(24);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(300);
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
                if (warm) {   // làm nóng JIT một lần để số đo lần đầu không bị thiệt
                    publish("Đang làm nóng JIT...");
                    FlightBenchmark.run(1000); BookingBenchmark.run(1000); SortBenchmark.run(1000);
                }
                List<Object[]> out = new ArrayList<>();
                publish("TV1: AVL Tree...");
                add(out, GROUPS[0], FlightBenchmark.run(n));
                publish("TV2: HashMap / Heap...");
                add(out, GROUPS[1], BookingBenchmark.run(n));
                publish("TV3: sắp xếp (Insertion Sort có thể mất vài giây ở N lớn)...");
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
                    status.setText("Xong với N = " + n + ". Tăng tốc = thời gian đối chứng / thời gian cấu trúc tự cài (>1 là tự cài nhanh hơn).");
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    status.setText("Lỗi khi chạy benchmark: " + c);
                } finally {
                    runBtn.setEnabled(true);
                    sizeBox.setEnabled(true);
                }
            }
        }.execute();
    }
}
