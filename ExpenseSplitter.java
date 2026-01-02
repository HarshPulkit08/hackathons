package hack2;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.JComboBox;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTabbedPane;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.DefaultCaret;
/* ================= DATA MODEL ================= */

class Member {
    String name;
    double balance = 0;
    Member(String n){name=n;}
}

class Expense {
    String payer;
    double amount;
    String note;
    long createdAt;

    Expense(String p,double a,String note){
        payer=p; amount=a; this.note = note;
        createdAt = System.currentTimeMillis();
    }
}

class Group {
    Map<String, Member> members = new LinkedHashMap<>();
    List<Expense> expenses = new ArrayList<>();

    void addMember(String n){
        if(n==null) return;
        n=n.trim();
        if(n.isEmpty()) return;
        if(!members.containsKey(n)) members.put(n,new Member(n));
        recompute();
    }

    void removeMember(String n){
        if(n==null || !members.containsKey(n)) return;
        members.remove(n);
        expenses.removeIf(e->e.payer.equals(n));
        recompute();
    }

    void addExpense(String p,double a,String note){
        expenses.add(new Expense(p,a,note));
        recompute();
    }

    void editExpense(int i,String p,double a,String note){
        if(i<0||i>=expenses.size()) return;
        Expense e=expenses.get(i);
        e.payer=p; e.amount=a; e.note=note;
        recompute();
    }

    void removeExpense(int i){
        if(i<0||i>=expenses.size()) return;
        expenses.remove(i);
        recompute();
    }

    private void recompute(){
        for(Member m:members.values()) m.balance=0;
        if(members.isEmpty()) return;
        for(Expense e:expenses){
            double share=e.amount/members.size();
            for(Member m:members.values()) m.balance-=share;
            if(members.containsKey(e.payer))
                members.get(e.payer).balance+=e.amount;
        }
    }

    String balances(){
        StringBuilder sb=new StringBuilder();
        for(Member m:members.values())
            sb.append(m.name).append(" : ₹").append(String.format("%.2f",m.balance)).append("\n");
        return sb.toString();
    }

    String simplify(){
        StringBuilder sb=new StringBuilder();
        List<Member>d=new ArrayList<>(),c=new ArrayList<>();
        for(Member m:members.values()){
            Member cp=new Member(m.name); cp.balance=m.balance;
            if(cp.balance<0) d.add(cp);
            else if(cp.balance>0) c.add(cp);
        }
        int i=0,j=0;
        while(i<d.size()&&j<c.size()){
            Member a=d.get(i),b=c.get(j);
            double x=Math.min(-a.balance,b.balance);
            sb.append(a.name+" pays ₹"+String.format("%.2f",x)+" to "+b.name+"\n");
            a.balance+=x; b.balance-=x;
            if(Math.abs(a.balance)<1e-9) i++;
            if(Math.abs(b.balance)<1e-9) j++;
        }
        return sb.length()==0?"All settled.\n":sb.toString();
    }

    Map<String,Double> totals(){
        Map<String,Double> m=new LinkedHashMap<>();
        for(Expense e:expenses)
            m.put(e.payer,m.getOrDefault(e.payer,0.0)+e.amount);
        return m;
    }
}

/* ================= CHART ================= */

class ChartPanel extends JPanel{
    enum Mode{BAR,PIE}
    Mode mode=Mode.BAR;
    Map<String,Double> data;
    ChartPanel(Map<String,Double>d){data=d;setPreferredSize(new Dimension(600,400));}
    void setMode(Mode m){mode=m;repaint();}
    protected void paintComponent(Graphics g){
        super.paintComponent(g);
        if(data==null||data.isEmpty()){g.drawString("No data",20,20);return;}
        double max=Collections.max(data.values());
        int w=getWidth(),h=getHeight(),pad=50,i=0;
        for(String k:data.keySet()){
            double v=data.get(k);
            int bh=(int)((v/max)*(h-2*pad));
            g.setColor(Color.BLUE);
            g.fillRect(pad+i*80,h-pad-bh,60,bh);
            g.setColor(Color.BLACK);
            g.drawString(k,pad+i*80,h-pad+15);
            i++;
        }
    }
}

/* ================= UI ================= */

public class ExpenseSplitter extends JFrame{

    Group group=new Group();

    DefaultListModel<String> memberModel=new DefaultListModel<>();
    DefaultComboBoxModel<String> payerModel=new DefaultComboBoxModel<>();

    JList<String> memberList=new JList<>(memberModel);
    JTable table;
    DefaultTableModel tableModel;
    JComboBox<String> payerCombo=new JComboBox<>(payerModel);
    JTextField amount=new JTextField(),note=new JTextField();
    JTextArea bal=new JTextArea(),settle=new JTextArea();

    public ExpenseSplitter(){
        setTitle("Expense Splitter");
        setSize(1100,600);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        tableModel=new DefaultTableModel(new Object[]{"Payer","Amount","Note"},0){
            public boolean isCellEditable(int r,int c){return false;}
        };
        table=new JTable(tableModel);

        JButton addM=new JButton("Add Member"),delM=new JButton("Remove");
        JButton addE=new JButton("Add"),editE=new JButton("Edit"),delE=new JButton("Delete");

        JPanel left=new JPanel(new BorderLayout());
        left.add(new JScrollPane(memberList),BorderLayout.CENTER);
        JPanel lb=new JPanel();lb.add(addM);lb.add(delM);
        left.add(lb,BorderLayout.SOUTH);

        JPanel centerTop=new JPanel(new GridLayout(2,4));
        centerTop.add(new JLabel("Payer"));centerTop.add(new JLabel("Amount"));
        centerTop.add(new JLabel("Note"));centerTop.add(new JLabel(""));
        centerTop.add(payerCombo);centerTop.add(amount);centerTop.add(note);
        JPanel cb=new JPanel();cb.add(addE);cb.add(editE);cb.add(delE);
        centerTop.add(cb);

        JPanel center=new JPanel(new BorderLayout());
        center.add(centerTop,BorderLayout.NORTH);
        center.add(new JScrollPane(table),BorderLayout.CENTER);

        JTabbedPane tabs=new JTabbedPane();
        tabs.add("Balances",new JScrollPane(bal));
        tabs.add("Settle",new JScrollPane(settle));

        JButton chart=new JButton("Chart");
        JPanel right=new JPanel(new BorderLayout());
        right.add(tabs,BorderLayout.CENTER);
        right.add(chart,BorderLayout.SOUTH);

        add(left,BorderLayout.WEST);
        add(center,BorderLayout.CENTER);
        add(right,BorderLayout.EAST);

        addM.addActionListener(e->{
            String n=JOptionPane.showInputDialog(this,"Name?");
            if(n!=null&&!n.trim().isEmpty()&&!group.members.containsKey(n)){
                group.addMember(n);
                memberModel.addElement(n);
                payerModel.addElement(n);
                refresh();
            }
        });

        delM.addActionListener(e->{
            String s=memberList.getSelectedValue();
            if(s!=null){group.removeMember(s);memberModel.removeElement(s);payerModel.removeElement(s);refresh();}
        });

        addE.addActionListener(e->{
            String p=(String)payerCombo.getSelectedItem();
            double a=Double.parseDouble(amount.getText());
            group.addExpense(p,a,note.getText());
            tableModel.addRow(new Object[]{p,a,note.getText()});
            refresh();
        });

        editE.addActionListener(e->{
            int r=table.getSelectedRow();
            if(r>=0){
                group.editExpense(r,(String)payerCombo.getSelectedItem(),Double.parseDouble(amount.getText()),note.getText());
                tableModel.setValueAt(payerCombo.getSelectedItem(),r,0);
                tableModel.setValueAt(amount.getText(),r,1);
                tableModel.setValueAt(note.getText(),r,2);
                refresh();
            }
        });

        delE.addActionListener(e->{
            int r=table.getSelectedRow();
            if(r>=0){group.removeExpense(r);tableModel.removeRow(r);refresh();}
        });

        chart.addActionListener(e->{
            JFrame f=new JFrame("Chart");
            f.add(new ChartPanel(group.totals()));
            f.pack();f.setVisible(true);
        });

        setLocationRelativeTo(null);
    }

    void refresh(){
        bal.setText(group.balances());
        settle.setText(group.simplify());
    }

    public static void main(String[]a){
        SwingUtilities.invokeLater(()->new ExpenseSplitter().setVisible(true));
    }
}
