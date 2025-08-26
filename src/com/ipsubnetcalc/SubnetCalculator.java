package com.ipsubnetcalc;

import javax.swing.*;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

/**
 * SubnetCalculator.java
 *
 * Upgraded version:
 * - Ported key spreadsheet formulas into Java methods
 * - VLSM allocator improved: unused space, fragmentation report, textual visual map
 * - Theme toggle (Cisco dark / Light)
 * - All previous features preserved
 *
 * Place this file in package com.subnet
 */
public class SubnetCalculator extends JFrame {
    // UI elements
    private final JTextField ipField = new JTextField("192.168.0.0");
    private final JTextField maskField = new JTextField("24");
    private final JTextArea resultArea = new JTextArea();
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();
    private final JList<String> historyList = new JList<>(historyModel);

    // Hosts enumeration cap
    private static final int HOST_ENUMERATION_CAP = 4096;

    // Theme toggle flag
    private boolean ciscoTheme = true;
    
 // ---------- JSON persistence for history ----------
    private static final String HISTORY_FILE = "subnet_data.json";
    private final Gson gson = new Gson();

    private void saveHistory() {
        try (FileWriter writer = new FileWriter(HISTORY_FILE)) {
            List<String> data = new ArrayList<>();
            for (int i = 0; i < historyModel.size(); i++) {
                data.add(historyModel.getElementAt(i));
            }
            gson.toJson(data, writer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadHistory() {
        try (FileReader reader = new FileReader(HISTORY_FILE)) {
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<List<String>>() {}.getType();
            List<String> data = gson.fromJson(reader, type);
            if (data != null) {
                historyModel.clear();
                for (String s : data) historyModel.addElement(s);
            }
        } catch (Exception e) {
            // File may not exist yet (first run), ignore
        }
    }

    
 //////////////////////// 

    public SubnetCalculator() {
        super("Subnetting Toolkit — CCNA Edition ");
        setIconImage(Toolkit.getDefaultToolkit().getImage(SubnetCalculator.class.getResource("/res/icon.png")));
        setTitle("Subnetting Toolkit — CCNA Edition ");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 820);
        setLocationRelativeTo(null);
        setResizable(false);

        
        initUI();
        loadHistory();
        
        
    }

    private void initUI() {
        // Colors for Cisco and Light themes
        Color ciscoBg = new Color(2, 48, 71);
        Color ciscoPanel = new Color(13, 94, 125);
        Color ciscoAccent = new Color(0, 153, 204);
        Color lightBg = new Color(245, 246, 250);
        Color lightPanel = new Color(230, 230, 235);
        Color lightAccent = new Color(10, 120, 180);

        applyTheme(ciscoTheme);

        // layout
        getContentPane().setLayout(new BorderLayout(8, 8));

        // header with toggle
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        JLabel title = new JLabel("Subnetting Toolkit — CCNA VLSM & Excel-Port");
        title.setFont(new Font("Segoe UI", Font.BOLD, 20));
        header.add(title, BorderLayout.WEST);
        JButton themeToggle = new JButton("Toggle Theme");
        header.add(themeToggle, BorderLayout.EAST);
        getContentPane().add(header, BorderLayout.NORTH);

        themeToggle.addActionListener(e -> {
            ciscoTheme = !ciscoTheme;
            applyTheme(ciscoTheme);
        });

        // Left panel inputs
        JPanel left = new JPanel();
        left.setLayout(null);
        left.setPreferredSize(new Dimension(400, 0));
        getContentPane().add(left, BorderLayout.WEST);

        JLabel ipLabel = new JLabel("Base IP / Network:");
        ipLabel.setBounds(12, 12, 220, 26);
        left.add(ipLabel);

        ipField.setBounds(12, 40, 360, 28);
        left.add(ipField);

        JLabel maskLabel = new JLabel("Mask (CIDR or dotted):");
        maskLabel.setBounds(12, 80, 220, 26);
        left.add(maskLabel);

        maskField.setBounds(12, 108, 360, 28);
        left.add(maskField);

        JButton calcBtn = new JButton("Calculate");
        calcBtn.setBounds(12, 150, 170, 36);
        left.add(calcBtn);

        JButton copyBtn = new JButton("Copy Summary");
        copyBtn.setBounds(202, 150, 170, 36);
        left.add(copyBtn);

        JButton exportHistory = new JButton("Export History (CSV)");
        exportHistory.setBounds(12, 198, 360, 36);
        left.add(exportHistory);

        // XLSX import & VLSM
        JButton importXlsxBtn = new JButton("Import .xlsx (Optional)");
        importXlsxBtn.setBounds(12, 248, 360, 36);
        left.add(importXlsxBtn);
        
     // attach event handler so the button works
        importXlsxBtn.addActionListener(e -> importXlsxRuntime());

        JLabel vlsmLabel = new JLabel("VLSM host reqs (csv):");
        vlsmLabel.setBounds(12, 296, 220, 26);
        left.add(vlsmLabel);

        JTextField vlsmField = new JTextField();
        vlsmField.setBounds(12, 324, 360, 28);
        left.add(vlsmField);

        JButton vlsmBtn = new JButton("Run VLSM");
        vlsmBtn.setBounds(12, 364, 360, 36);
        left.add(vlsmBtn);

        JLabel histLabel = new JLabel("History");
        histLabel.setBounds(12, 410, 120, 20);
        left.add(histLabel);

        JScrollPane histScroll = new JScrollPane(historyList);
        histScroll.setBounds(12, 434, 360, 300);
        left.add(histScroll);

        // Attach DocumentFilters
        ((AbstractDocument) ipField.getDocument()).setDocumentFilter(new IPInputFilter());
        ((AbstractDocument) maskField.getDocument()).setDocumentFilter(new IPInputFilter());
        ((AbstractDocument) vlsmField.getDocument()).setDocumentFilter(new VLSMInputFilter());

        ipField.setToolTipText("e.g., 192.168.0.0");
        maskField.setToolTipText("e.g., 24 or 255.255.255.0");
        vlsmField.setToolTipText("e.g., 200,50,12");

        // Center: tabbed output
        JTabbedPane tabs = new JTabbedPane();
        resultArea.setEditable(false);
        resultArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane sumScroll = new JScrollPane(resultArea);
        tabs.addTab("Summary", sumScroll);

        JTextArea binaryArea = new JTextArea();
        binaryArea.setEditable(false);
        binaryArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane binScroll = new JScrollPane(binaryArea);
        tabs.addTab("Binary", binScroll);

        DefaultListModel<String> hostsModel = new DefaultListModel<>();
        JList<String> hostsList = new JList<>(hostsModel);
        JScrollPane hostScroll = new JScrollPane(hostsList);
        tabs.addTab("Hosts", hostScroll);
///////////////////////////////////////////////////////////////////////
     // ---- VLSM panel: table + textual report + export button ----
        final DefaultTableModel vlsmTableModel = new DefaultTableModel(
                new String[]{"#", "Network", "Prefix", "Mask", "Usable Hosts", "Block Size", "Range"}, 0
        );
        final JTable vlsmTable = new JTable(vlsmTableModel);
        vlsmTable.setAutoCreateRowSorter(true);
        vlsmTable.setFillsViewportHeight(true);
        vlsmTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane vlsmTableScroll = new JScrollPane(vlsmTable);

        final JTextArea vlsmTextArea = new JTextArea();
        vlsmTextArea.setEditable(false);
        vlsmTextArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane vlsmTextScroll = new JScrollPane(vlsmTextArea);

        JSplitPane vlsmSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, vlsmTableScroll, vlsmTextScroll);
        vlsmSplit.setResizeWeight(0.65);

        JPanel vlsmPanel = new JPanel(new BorderLayout());
        vlsmPanel.add(vlsmSplit, BorderLayout.CENTER);

        JButton vlsmExportBtn = new JButton("Export VLSM CSV");
        JPanel vlsmBottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        vlsmBottom.add(vlsmExportBtn);
        vlsmPanel.add(vlsmBottom, BorderLayout.SOUTH);

        tabs.addTab("VLSM (Allocations)", vlsmPanel);



        getContentPane().add(tabs, BorderLayout.CENTER);

        // Buttons actions
        calcBtn.addActionListener(e -> {
            hostsModel.clear();
            binaryArea.setText("");
            try {
                calculateAndDisplay(binaryArea, hostsModel);
            } catch (Exception ex) {
                // calculateAndDisplay handles errors
            }
        });

        copyBtn.addActionListener(e -> {
            String s = resultArea.getText();
            if (s != null && !s.isEmpty()) {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s), null);
                JOptionPane.showMessageDialog(this, "Summary copied to clipboard.");
            }
        });

        exportHistory.addActionListener(e -> {
            exportHistoryCsv();
        });

        vlsmBtn.addActionListener(e -> {
            try {
                String baseIp = ipField.getText().trim();
                String baseMask = maskField.getText().trim();
                String csv = vlsmField.getText().trim();
                if (csv.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Enter host counts separated by commas.", "Input needed", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                List<Integer> reqs = Arrays.stream(csv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(Integer::parseInt)
                        .collect(Collectors.toList());

                VlsmResult vr = vlsmAllocateEnhanced(baseIp, baseMask, reqs);

                // Update the text area with the report
                vlsmTextArea.setText(vr.reportText);

                // TODO: If you want to also populate the VLSM table:
                vlsmTableModel.setRowCount(0); // clear old rows
                String[] lines = vr.reportText.split("\n");
                int idx = 1;
                for (String line : lines) {
                    if (line.contains("/")) { // crude way to filter subnet rows
                        // Example: " 1) 192.168.0.0/26 mask=255.255.255.192 usable=62 block=64"
                        String[] parts = line.trim().split("\\s+");
                        if (parts.length >= 2) {
                            String net = parts[1]; // e.g., 192.168.0.0/26
                            String prefix = net.contains("/") ? net.split("/")[1] : "";
                            vlsmTableModel.addRow(new Object[]{idx++, net, prefix, "", "", "", ""});
                        }
                    }
                }

                // Switch to the VLSM tab
                tabs.setSelectedComponent(vlsmPanel);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "VLSM input must be numbers separated by commas.", "Input error", JOptionPane.ERROR_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "VLSM error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });


        // history double click to populate
        historyList.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    String sel = historyList.getSelectedValue();
                    if (sel != null) {
                        // format ip/prefix => network
                        String left = sel.split("=>")[0].trim();
                        String[] p = left.split("/");
                        if (p.length >= 2) {
                            ipField.setText(p[0]);
                            maskField.setText(p[1]);
                        }
                    }
                }
            }
        });

        // style initial theme
        applyTheme(ciscoTheme);
    }

    private void applyTheme(boolean cisco) {
        Color bg = cisco ? new Color(2, 48, 71) : new Color(245, 246, 250);
        Color panel = cisco ? new Color(13, 94, 125) : new Color(230, 230, 235);

        // Apply recursively to everything inside the frame
        applyThemeToComponent(getContentPane(), bg);

        // Special tweak: resultArea (dark background for Cisco)
        resultArea.setBackground(cisco ? new Color(1, 26, 35) : Color.WHITE);
        resultArea.setForeground(getContrastColor(resultArea.getBackground()));

        // Force repaint
        SwingUtilities.updateComponentTreeUI(this);
    }

    // ---------- Calculation and display ----------
    private void calculateAndDisplay(JTextArea binaryArea, DefaultListModel<String> hostsModel) {
        String ip = ipField.getText().trim();
        String mask = maskField.getText().trim();

        // Validate IP (4 octets 0-255)
        String[] ipParts = ip.split("\\.");
        if (ipParts.length != 4) {
            showFieldError(ipField, "IP must be 4 octets (e.g., 192.168.0.0)");
            return;
        }
        int[] ipOct = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                ipOct[i] = Integer.parseInt(ipParts[i]);
                if (ipOct[i] < 0 || ipOct[i] > 255) throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            showFieldError(ipField, "IP octets must be 0-255");
            return;
        }

        // Validate mask (CIDR or dotted)
        Integer prefix = null;
        int maskNum = 0;
        try {
            if (mask.startsWith("/")) mask = mask.substring(1);
            if (mask.contains(".")) {
                String[] mparts = mask.split("\\.");
                if (mparts.length != 4) {
                    showFieldError(maskField, "Mask must be dotted (255.255.255.0) or CIDR (24)");
                    return;
                }
                int mm = 0;
                for (String s : mparts) {
                    int v = Integer.parseInt(s);
                    if (v < 0 || v > 255) throw new NumberFormatException();
                    mm = (mm << 8) | v;
                }
                if (!isContiguousMask(mm)) {
                    showFieldError(maskField, "Mask is non-contiguous (invalid)");
                    return;
                }
                maskNum = mm;
                prefix = Integer.bitCount(maskNum);
            } else {
                prefix = Integer.parseInt(mask);
                if (prefix < 0 || prefix > 32) {
                    showFieldError(maskField, "CIDR prefix must be 0-32");
                    return;
                }
                maskNum = maskFromPrefix(prefix);
            }
        } catch (NumberFormatException ex) {
            showFieldError(maskField, "Mask contains invalid numbers");
            return;
        }

        int ipInt = ipToInt(ipOct);
        int network = ipInt & maskNum;
        int broadcast = network | (~maskNum);

        String networkStr = intToIp(network);
        String broadcastStr = intToIp(broadcast);
        long usable = hostCount(prefix);
        int first = firstHost(network, broadcast, prefix);
        int last = lastHost(network, broadcast, prefix);
        String wildcard = intToIp(~maskNum);
        String ipClass = ipClassFromFirstOctet(ipOct[0]);

        // Build summary
        StringBuilder s = new StringBuilder();
        s.append(String.format("IP Address  : %s%n", ip));
        s.append(String.format("Subnet Mask : %s  (/ %d)%n", intToIp(maskNum), prefix));
        s.append(String.format("Wildcard    : %s%n", wildcard));
        s.append(String.format("Network     : %s%n", networkStr));
        s.append(String.format("Broadcast   : %s%n", broadcastStr));
        s.append(String.format("First Host  : %s%n", (usable >= 1 ? intToIp(first) : "N/A")));
        s.append(String.format("Last Host   : %s%n", (usable >= 1 ? intToIp(last) : "N/A")));
        s.append(String.format("Usable hosts: %d%n", usable));
        s.append(String.format("IP Class    : %s%n", ipClass));
        s.append("\n--- Binary per octet ---\n");
        s.append("IP       : ").append(toBinaryOctets(ipInt)).append("\n");
        s.append("Mask     : ").append(toBinaryOctets(maskNum)).append("\n");
        s.append("Network  : ").append(toBinaryOctets(network)).append("\n");
        s.append("Broadcast: ").append(toBinaryOctets(broadcast)).append("\n");

        resultArea.setText(s.toString());

        // binary display
        StringBuilder bin = new StringBuilder();
        bin.append("IP       : ").append(toBinaryOctets(ipInt)).append("\n");
        bin.append("Mask     : ").append(toBinaryOctets(maskNum)).append("\n");
        bin.append("Network  : ").append(toBinaryOctets(network)).append("\n");
        bin.append("Broadcast: ").append(toBinaryOctets(broadcast)).append("\n");
        binaryArea.setText(bin.toString());

        // add to history
        String hist = String.format("%s/%d => %s", ip, prefix, networkStr);
        historyModel.add(0, hist);
        saveHistory();

        // hosts enumeration
        hostsModel.clear();
        if (usable <= 0) hostsModel.addElement("No usable hosts for this prefix.");
        else if (usable > HOST_ENUMERATION_CAP) hostsModel.addElement(String.format("Host count %d exceeds cap (%d).", usable, HOST_ENUMERATION_CAP));
        else {
            for (long i = first; i <= last; i++) hostsModel.addElement(intToIp((int) i));
        }
    }

    // ---------- VLSM enhanced allocator with fragmentation & visual map ----------
    private static class VlsmAlloc {
        String network;       // starting address
        int prefix;           // prefix length
        String maskDotted;    // dotted mask
        long usableHosts;
        long blockSize;       // total addresses in block
    }

    private static class VlsmResult {
        String reportText;
    }

    /**
     * vlsmAllocateEnhanced: best-fit descending with fragmentation/unallocated reporting and textual map
     */
    private VlsmResult vlsmAllocateEnhanced(String baseIp, String baseMask, List<Integer> reqHosts) throws Exception {
        // validate base ip
        String[] bparts = baseIp.split("\\.");
        if (bparts.length != 4) throw new IllegalArgumentException("Base IP invalid");
        int[] baseOct = new int[4];
        for (int i = 0; i < 4; i++) {
            baseOct[i] = Integer.parseInt(bparts[i]);
            if (baseOct[i] < 0 || baseOct[i] > 255) throw new IllegalArgumentException("Base IP invalid");
        }
        int baseIpInt = ipToInt(baseOct);

        int baseMaskNum;
        int basePrefix;
        if (baseMask.contains(".")) {
            String[] mp = baseMask.split("\\.");
            int mm = 0;
            for (String s : mp) mm = (mm << 8) | Integer.parseInt(s);
            if (!isContiguousMask(mm)) throw new IllegalArgumentException("Base mask not contiguous");
            baseMaskNum = mm;
            basePrefix = prefixFromMask(mm);
        } else {
            basePrefix = Integer.parseInt(baseMask);
            baseMaskNum = maskFromPrefix(basePrefix);
        }

        // Sort descending (largest first)
        List<Integer> sorted = new ArrayList<>(reqHosts);
        sorted.sort(Comparator.reverseOrder());

        List<VlsmAlloc> allocated = new ArrayList<>();
        long baseStart = baseIpInt & baseMaskNum;
        long baseSize = (1L << (32 - basePrefix));

        long current = baseStart;

        for (int req : sorted) {
            // find smallest prefix (largest numeric prefix) that fits req usable hosts
            int chosenPrefix = -1;
            for (int p = 32; p >= 0; p--) {
                long usable = hostCount(p);
                if (usable >= req) {
                    chosenPrefix = p;
                }
            }
            if (chosenPrefix == -1) throw new IllegalArgumentException("Cannot fit requirement: " + req);

            int maskForAlloc = maskFromPrefix(chosenPrefix);
            long blockSize = (1L << (32 - chosenPrefix));
            long aligned = (current + blockSize - 1) / blockSize * blockSize;
            long end = aligned + blockSize;
            if (aligned < baseStart || end > baseStart + baseSize) {
                throw new IllegalArgumentException("Not enough address space to allocate host requirement: " + req);
            }
            VlsmAlloc a = new VlsmAlloc();
            a.network = intToIp((int) aligned);
            a.prefix = chosenPrefix;
            a.maskDotted = intToIp(maskForAlloc);
            a.usableHosts = hostCount(chosenPrefix);
            a.blockSize = blockSize;
            allocated.add(a);
            current = end;
        }

        // After allocations, compute unused ranges and fragmentation
        List<long[]> freeRanges = new ArrayList<>();
        allocated.sort(Comparator.comparingLong(a -> ipToLong(a.network)));
        long scan = baseStart;
        for (VlsmAlloc a : allocated) {
            long startA = ipToLong(a.network);
            if (scan < startA) {
                freeRanges.add(new long[]{scan, startA - 1});
            }
            scan = startA + a.blockSize;
        }
        if (scan < baseStart + baseSize) freeRanges.add(new long[]{scan, baseStart + baseSize - 1});

        long totalFree = 0;
        StringBuilder map = new StringBuilder();
        map.append(String.format("Base network: %s/%d (%d addresses)%n", intToIp((int) baseStart), basePrefix, baseSize));
        map.append("Allocations (in descending requested order):\n");
        int idx = 1;
        long used = 0;
        for (VlsmAlloc a : allocated) {
            map.append(String.format("%2d) %s/%d  mask=%s  usable=%d  block=%d%n",
                    idx++, a.network, a.prefix, a.maskDotted, a.usableHosts, a.blockSize));
            used += a.blockSize;
        }
        map.append("\nFree Ranges:\n");
        for (long[] fr : freeRanges) {
            long sz = fr[1] - fr[0] + 1;
            totalFree += sz;
            map.append(String.format("- %s - %s  (%d addresses)%n", intToIp((int) fr[0]), intToIp((int) fr[1]), sz));
        }
        map.append(String.format("%nTotal allocated addresses: %d%nTotal free addresses: %d%n", used, totalFree));
        map.append(String.format("Fragmentation (number of free blocks): %d%n", freeRanges.size()));

        map.append("\n--- Visual map (allocated: [A], free: [ ] ) ---\n");
        long pointer = baseStart;
        int visualLimit = 100;
        int printed = 0;
        for (VlsmAlloc a : allocated) {
            long startA = ipToLong(a.network);
            if (pointer < startA) {
                map.append(String.format("[ ] %s - %s%n", intToIp((int) pointer), intToIp((int) (startA - 1))));
                printed++;
                if (printed > visualLimit) break;
            }
            map.append(String.format("[A] %s - %s  (%d addr)%n", a.network, intToIp((int) (ipToLong(a.network) + a.blockSize - 1)), a.blockSize));
            printed++;
            if (printed > visualLimit) break;
            pointer = ipToLong(a.network) + a.blockSize;
        }
        if (pointer < baseStart + baseSize && printed <= visualLimit) {
            map.append(String.format("[ ] %s - %s%n", intToIp((int) pointer), intToIp((int) (baseStart + baseSize - 1))));
        }

        VlsmResult vr = new VlsmResult();
        vr.reportText = map.toString();
        return vr;
    }

    // ---------- XLSX import (optional) ----------
    private void importXlsxRuntime() {
        // optional: use Apache POI via reflection
        try {
            Class.forName("org.apache.poi.xssf.usermodel.XSSFWorkbook");
        } catch (ClassNotFoundException e) {
            throw new UnsupportedOperationException("Apache POI not present. Add poi-ooxml to enable XLSX import.");
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select XLSX");
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = chooser.getSelectedFile();
        try (FileInputStream fis = new FileInputStream(f)) {
            Object wb = Class.forName("org.apache.poi.xssf.usermodel.XSSFWorkbook")
                    .getConstructor(java.io.InputStream.class).newInstance(fis);
            Object sheet = wb.getClass().getMethod("getSheetAt", int.class).invoke(wb, 0);
            // try to read A1 and B1 as ip/mask
            Object row0 = sheet.getClass().getMethod("getRow", int.class).invoke(sheet, 0);
            if (row0 != null) {
                Object cellA = row0.getClass().getMethod("getCell", int.class).invoke(row0, 0);
                if (cellA != null) {
                    Object valA = cellA.getClass().getMethod("toString").invoke(cellA);
                    ipField.setText(valA.toString());
                }
                Object cellB = row0.getClass().getMethod("getCell", int.class).invoke(row0, 1);
                if (cellB != null) {
                    Object valB = cellB.getClass().getMethod("toString").invoke(cellB);
                    maskField.setText(valB.toString());
                }
            }
            wb.getClass().getMethod("close").invoke(wb);
            JOptionPane.showMessageDialog(this, "Imported top-left cells (A1/B1) as IP/mask if present.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Import failed: " + ex.getMessage(), "Import error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportHistoryCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save history");
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = chooser.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".csv")) f = new File(f.getParentFile(), f.getName() + ".csv");
        try (PrintWriter pw = new PrintWriter(f)) {
            pw.println("Record");
            for (int i = 0; i < historyModel.size(); i++) pw.println("\"" + historyModel.get(i).replace("\"", "\"\"") + "\"");
            JOptionPane.showMessageDialog(this, "Saved to " + f.getAbsolutePath());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

 // ---------- Utility and ported spreadsheet methods ----------
    private void showFieldError(JTextField f, String msg) {
        f.setBorder(new LineBorder(Color.RED, 2));
        JOptionPane.showMessageDialog(this, msg, "Input Error", JOptionPane.ERROR_MESSAGE);

        // Use the Swing Timer (javax.swing.Timer) — fully qualified here to avoid conflict with java.util.Timer
        javax.swing.Timer timer = new javax.swing.Timer(1600, e ->
            f.setBorder(UIManager.getLookAndFeel().getDefaults().getBorder("TextField.border"))
        );
        timer.setRepeats(false);
        timer.start();
    }

    private static int ipToInt(int[] oct) {
        int v = 0;
        for (int o : oct) v = (v << 8) | (o & 0xFF);
        return v;
    }

    private static int ipToInt(String ip) {
        String[] parts = ip.split("\\.");
        int v = 0;
        for (String p : parts) v = (v << 8) | Integer.parseInt(p);
        return v;
    }

    private static long ipToLong(String ip) {
        return ipToInt(ip) & 0xFFFFFFFFL;
    }

    private static String intToIp(int v) {
        return String.format("%d.%d.%d.%d", (v >>> 24) & 0xFF, (v >>> 16) & 0xFF, (v >>> 8) & 0xFF, v & 0xFF);
    }

    private static int maskFromPrefix(int prefix) {
        if (prefix == 0) return 0;
        return (int) ((0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL);
    }

    private static boolean isContiguousMask(int mask) {
        long um = mask & 0xFFFFFFFFL;
        String bits = String.format("%32s", Long.toBinaryString(um)).replace(' ', '0');
        return !bits.contains("01");
    }

    private static int prefixFromMask(int mask) {
        if (!isContiguousMask(mask)) throw new IllegalArgumentException("Non-contiguous mask");
        return Long.bitCount(mask & 0xFFFFFFFFL);
    }

    private static String toBinaryOctets(int v) {
        String a = String.format("%8s", Integer.toBinaryString((v >>> 24) & 0xFF)).replace(' ', '0');
        String b = String.format("%8s", Integer.toBinaryString((v >>> 16) & 0xFF)).replace(' ', '0');
        String c = String.format("%8s", Integer.toBinaryString((v >>> 8) & 0xFF)).replace(' ', '0');
        String d = String.format("%8s", Integer.toBinaryString(v & 0xFF)).replace(' ', '0');
        return a + " " + b + " " + c + " " + d;
    }

    private static long hostCount(int prefix) {
        if (prefix < 31) return (1L << (32 - prefix)) - 2;
        if (prefix == 31) return 2;
        return 1;
    }

    private static int firstHost(int network, int broadcast, int prefix) {
        if (prefix < 31) return network + 1;
        if (prefix == 31) return network;
        return network;
    }

    private static int lastHost(int network, int broadcast, int prefix) {
        if (prefix < 31) return broadcast - 1;
        if (prefix == 31) return broadcast;
        return network;
    }

    private static String ipClassFromFirstOctet(int o) {
        if (o >= 1 && o <= 126) return "Class A";
        if (o >= 128 && o <= 191) return "Class B";
        if (o >= 192 && o <= 223) return "Class C";
        if (o >= 224 && o <= 239) return "Class D (Multicast)";
        return "Class E (Experimental)";
    }

    // ---------- Ported spreadsheet-like utility functions ----------
    private static long pow2(int exp) {
        if (exp < 0 || exp > 63) throw new IllegalArgumentException("exp out of range");
        return 1L << exp;
    }

    private static long hostCountFromExp(int exp) {
        if (exp < 0 || exp > 32) throw new IllegalArgumentException("exp out of range");
        if (exp == 32) return 1;
        if (exp == 31) return 2;
        return (1L << exp) - 2;
    }

    private static int octetFromBits(boolean b7, boolean b6, boolean b5, boolean b4, boolean b3, boolean b2, boolean b1, boolean b0) {
        int v = 0;
        v |= (b7 ? 128 : 0);
        v |= (b6 ? 64 : 0);
        v |= (b5 ? 32 : 0);
        v |= (b4 ? 16 : 0);
        v |= (b3 ? 8 : 0);
        v |= (b2 ? 4 : 0);
        v |= (b1 ? 2 : 0);
        v |= (b0 ? 1 : 0);
        return v;
    }

    // ---------- Input filters ----------
    static class IPInputFilter extends DocumentFilter {
        private static final String ALLOWED = "0123456789./";
        @Override
        public void insertString(FilterBypass fb, int offset, String string, AttributeSet attr) throws BadLocationException {
            if (string != null && isAllowed(string)) super.insertString(fb, offset, string, attr);
        }
        @Override
        public void replace(FilterBypass fb, int offset, int length, String string, AttributeSet attrs) throws BadLocationException {
            if (string != null && isAllowed(string)) super.replace(fb, offset, length, string, attrs);
        }
        private boolean isAllowed(String s) {
            for (char c : s.toCharArray()) if (ALLOWED.indexOf(c) == -1) return false;
            return true;
        }
    }

    static class VLSMInputFilter extends DocumentFilter {
        private static final String ALLOWED = "0123456789, ";
        @Override
        public void insertString(FilterBypass fb, int offset, String string, AttributeSet attr) throws BadLocationException {
            if (string != null && isAllowed(string)) super.insertString(fb, offset, string, attr);
        }
        @Override
        public void replace(FilterBypass fb, int offset, int length, String string, AttributeSet attrs) throws BadLocationException {
            if (string != null && isAllowed(string)) super.replace(fb, offset, length, string, attrs);
        }
        private boolean isAllowed(String s) {
            for (char c : s.toCharArray()) if (ALLOWED.indexOf(c) == -1) return false;
            return true;
        }
    }

    // ---------- Main ----------
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                for (UIManager.LookAndFeelInfo i : UIManager.getInstalledLookAndFeels())
                    if ("Nimbus".equals(i.getName())) UIManager.setLookAndFeel(i.getClassName());
            } catch (Exception ignored) {}
            new SubnetCalculator().setVisible(true);
        });
    }
    
    //helper method for contrast
    private Color getContrastColor(Color bg) {
        // Formula: luminance perception based on human vision
        double luminance = (0.299 * bg.getRed() + 0.587 * bg.getGreen() + 0.114 * bg.getBlue()) / 255;
        return luminance > 0.5 ? Color.BLACK : Color.WHITE;
    }
    
    
    //theme switcher
  
    private void applyThemeToComponent(Component comp, Color bg) {
        Color fg = getContrastColor(bg);

        comp.setBackground(bg);
        comp.setForeground(fg);

        // Special handling for JTabbedPane
        if (comp instanceof JTabbedPane) {
            JTabbedPane tabs = (JTabbedPane) comp;
            tabs.setBackground(bg);
            tabs.setForeground(fg);

            // Also update each tab's background + text color
            for (int i = 0; i < tabs.getTabCount(); i++) {
                tabs.setBackgroundAt(i, bg);
                tabs.setForegroundAt(i, fg);
            }
        }

        if (comp instanceof JPanel || comp instanceof JScrollPane || comp instanceof JSplitPane) {
            comp.setBackground(bg);
        }

        if (comp instanceof Container) {
            for (Component child : ((Container) comp).getComponents()) {
                applyThemeToComponent(child, bg);
            }
        }
    }
   
 
    //////////////////////////////////
    ///add more features here

}


