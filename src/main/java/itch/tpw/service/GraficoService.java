package itch.tpw.service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.io.ByteArrayOutputStream;
import java.text.DecimalFormat;
import java.util.List;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.labels.StandardCategoryItemLabelGenerator;
import org.jfree.chart.labels.StandardPieSectionLabelGenerator;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.plot.RingPlot;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.chart.ui.RectangleInsets;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.general.DefaultPieDataset;
import org.springframework.stereotype.Service;

@Service
public class GraficoService {


    private static final Color[] PALETA = {
            new Color(41, 128, 185),  // Azul 
            new Color(39, 174, 96),   // Verde esmeralda
            new Color(142, 68, 173),  // Morado
            new Color(243, 156, 18),  // Naranja
            new Color(231, 76, 60),   // Rojo coral
            new Color(52, 73, 94)     // Gris oscuro/Azul marino
    };

    private static final Font FUENTE_TITULO = new Font("Helvetica Neue", Font.BOLD, 18);
    private static final Font FUENTE_ETIQUETAS = new Font("Helvetica Neue", Font.PLAIN, 12);

    public byte[] generarPieChart(String titulo, List<String> labels, List<Long> values) throws Exception {
        long suma = values.stream().filter(v -> v != null && v > 0).mapToLong(Long::longValue).sum();
        if (labels == null || labels.isEmpty() || suma == 0) return generarPlaceholder("Sin datos registrados");

        DefaultPieDataset<String> dataset = new DefaultPieDataset<>();
        for (int i = 0; i < labels.size(); i++) {
            if (values.get(i) != null && values.get(i) > 0) {
                dataset.setValue(labels.get(i), values.get(i));
            }
        }

        
        JFreeChart chart = ChartFactory.createRingChart(titulo, dataset, true, true, false);
        estilizarGraficoGeneral(chart);

        RingPlot plot = (RingPlot) chart.getPlot();
        plot.setSectionDepth(0.30); 
        plot.setBackgroundPaint(Color.WHITE);
        plot.setOutlineVisible(false);
        plot.setShadowPaint(null); 
        plot.setSeparatorsVisible(true);
        plot.setSeparatorPaint(Color.WHITE);
        plot.setSeparatorStroke(new BasicStroke(2.0f));
        
        plot.setLabelFont(FUENTE_ETIQUETAS);
        plot.setLabelBackgroundPaint(Color.WHITE);
        plot.setLabelOutlinePaint(null);
        plot.setLabelShadowPaint(null);
        plot.setLabelGenerator(new StandardPieSectionLabelGenerator(
                "{0}: {1} ({2})", new DecimalFormat("0"), new DecimalFormat("0.0%")));

        
        int i = 0;
        for (Object key : dataset.getKeys()) {
            plot.setSectionPaint((Comparable<?>) key, PALETA[i % PALETA.length]);
            i++;
        }
        
        return chartToPng(chart, 750, 440);
    }

    public byte[] generarBarChart(String titulo, String ejeX, String ejeY, List<String> labels, List<Long> values) throws Exception {
        if (labels == null || labels.isEmpty()) return generarPlaceholder("Sin datos registrados");

        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (int i = 0; i < labels.size(); i++) {
            dataset.addValue(values.get(i) != null ? values.get(i) : 0L, ejeY, labels.get(i));
        }

        JFreeChart chart = ChartFactory.createBarChart(titulo, ejeX, ejeY, dataset, PlotOrientation.VERTICAL, false, true, false);
        estilizarGraficoGeneral(chart);

        CategoryPlot plot = chart.getCategoryPlot();
        plot.setBackgroundPaint(Color.WHITE); 
        plot.setOutlineVisible(false); 
        plot.setRangeGridlinePaint(new Color(230, 230, 230)); 
        plot.setDomainGridlinesVisible(false);

        
        BarRenderer renderer = (BarRenderer) plot.getRenderer();
        
        
        renderer.setBarPainter(new StandardBarPainter()); 
        
        renderer.setDrawBarOutline(false); 
        renderer.setItemMargin(0.15); 
        renderer.setMaximumBarWidth(0.15); 

        // Etiquetas encima de las barras
        renderer.setDefaultItemLabelGenerator(new StandardCategoryItemLabelGenerator());
        renderer.setDefaultItemLabelsVisible(true);
        renderer.setDefaultItemLabelFont(FUENTE_ETIQUETAS);
        
        // Colores
        renderer.setSeriesPaint(0, PALETA[0]); // Usar el azul para todas las barras

        
        plot.getDomainAxis().setTickLabelFont(FUENTE_ETIQUETAS);
        plot.getDomainAxis().setAxisLineVisible(false);
        plot.getRangeAxis().setTickLabelFont(FUENTE_ETIQUETAS);
        plot.getRangeAxis().setAxisLineVisible(false);

        return chartToPng(chart, 750, 440);
    }

    private void estilizarGraficoGeneral(JFreeChart chart) {
        chart.setBackgroundPaint(Color.WHITE);
        chart.getTitle().setFont(FUENTE_TITULO);
        chart.getTitle().setPaint(new Color(44, 62, 80));
        chart.setPadding(new RectangleInsets(15, 15, 15, 15));
        
        if(chart.getLegend() != null) {
            chart.getLegend().setFrame(org.jfree.chart.block.BlockBorder.NONE);
            chart.getLegend().setItemFont(FUENTE_ETIQUETAS);
        }
    }

    private byte[] generarPlaceholder(String mensaje) throws Exception {
        DefaultPieDataset<String> ds = new DefaultPieDataset<>();
        ds.setValue(mensaje, 1);
        JFreeChart chart = ChartFactory.createPieChart(mensaje, ds, false, false, false);
        estilizarGraficoGeneral(chart);
        return chartToPng(chart, 750, 440);
    }

    private byte[] chartToPng(JFreeChart chart, int width, int height) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ChartUtils.writeChartAsPNG(baos, chart, width, height);
            return baos.toByteArray();
        }
    }
}