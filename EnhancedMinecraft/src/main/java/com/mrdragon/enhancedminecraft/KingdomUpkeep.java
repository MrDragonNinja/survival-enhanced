package com.mrdragon.enhancedminecraft;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.file.FileConfiguration;
import java.util.Locale;
import java.util.HashMap;

final class KingdomUpkeep {
    static final Material[] ITEMS = {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND};
    static final Material[] BLOCKS = {Material.IRON_BLOCK, Material.GOLD_BLOCK, Material.DIAMOND_BLOCK};
    static final String[] NAMES = {"Iron", "Gold", "Diamonds"};
    private final EnhancedMinecraft plugin;
    private final KingdomManager manager;
    private final double interval;
    private final double claimGrace;
    private final double protectionGrace;
    private final int free;
    private final int[] limits = new int[4];
    private final double[][] rates = new double[5][3];
    private long last = System.nanoTime();

    KingdomUpkeep(EnhancedMinecraft plugin, KingdomManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        FileConfiguration c = plugin.getConfig();
        c.addDefault("upkeep.interval-hours", 12.0);
        c.addDefault("upkeep.free-chunks", 4);
        c.addDefault("upkeep.claim-grace-hours", 6.0);
        c.addDefault("upkeep.protection-grace-hours", 72.0);
        int[] defaults = {10,25,50,100};
        double[][] defaultsRates = {{1,.5,0},{2,1,0},{3,2,0},{4,3,.1},{5,4,.2}};
        for (int i=0;i<5;i++) {
            String path="upkeep.tiers."+(i+1)+".";
            if(i<4) c.addDefault(path+"through-chunk", defaults[i]);
            for(int j=0;j<3;j++) c.addDefault(path+NAMES[j].toLowerCase(Locale.ROOT),defaultsRates[i][j]);
        }
        c.addDefault("territory.buffer-chunks",3);
        c.addDefault("territory.claim-iron",10);
        c.addDefault("territory.debt-points-per-hour",10.0);
        c.addDefault("territory.max-penalty-hours",48);
        c.options().copyDefaults(true);
        manager.buffer=Math.max(0,c.getInt("territory.buffer-chunks"));
        manager.claimPrice=Math.max(0,c.getInt("territory.claim-iron"));
        manager.debtPerHour=positive(c.getDouble("territory.debt-points-per-hour"),10);
        manager.maxPenaltyHours=Math.max(0,Math.min(48,c.getInt("territory.max-penalty-hours")));
        plugin.saveConfig();
        interval = positive(c.getDouble("upkeep.interval-hours"),12)*3600;
        claimGrace = positive(c.getDouble("upkeep.claim-grace-hours"),6)*3600;
        protectionGrace = positive(c.getDouble("upkeep.protection-grace-hours"),72)*3600;
        free = Math.max(0,c.getInt("upkeep.free-chunks"));
        for(int i=0;i<5;i++) {
            String path="upkeep.tiers."+(i+1)+".";
            if(i<4) limits[i]=Math.max(i==0?0:limits[i-1],c.getInt(path+"through-chunk"));
            for(int j=0;j<3;j++) {
                double v=c.getDouble(path+NAMES[j].toLowerCase(Locale.ROOT));
                rates[i][j]=Double.isFinite(v)&&v>=0?v:defaultsRates[i][j];
            }
        }
    }

    private double positive(double v,double fallback) { return Double.isFinite(v)&&v>0?v:fallback; }
    double[] cost(Kingdom kingdom) {
        int chunks=kingdom.getClaims().size();
        double[] result=new double[3];
        int lower=free;
        for(int i=0;i<5;i++) {
            int upper=i==4?chunks:Math.min(chunks,limits[i]);
            int count=Math.max(0,upper-lower);
            for(int j=0;j<3;j++) result[j]+=count*rates[i][j];
            lower=Math.max(lower,upper);
        }
        for(int j=0;j<3;j++) result[j]*=1-0.05*kingdom.upgradeRank(KingdomUpgrade.INFRASTRUCTURE);
        return result;
    }
    boolean canClaim(Kingdom k) { return !k.treasury.unpaid() || k.treasury.overdue<claimGrace; }
    boolean protectedLand(Kingdom k) { return !k.treasury.unpaid() || k.treasury.overdue<protectionGrace; }
    String status(Kingdom k) {
        if(!protectedLand(k)) return "Protection disabled - unpaid upkeep";
        if(k.treasury.unpaid() && k.treasury.overdue>=86400) return "Delinquent - claiming locked";
        if(!canClaim(k)) return "Unpaid upkeep - claiming locked";
        return k.treasury.unpaid()?"Unpaid upkeep - grace period":"Upkeep current";
    }
    String next(Kingdom k) { return String.format(Locale.ROOT,"%.1f hours",Math.max(0,interval-k.treasury.elapsed)/3600); }
    String coverage(Kingdom k) {
        if(k.treasury.unpaid()) return "Unpaid upkeep";
        double[] cost=cost(k);
        double cycles=Double.POSITIVE_INFINITY;
        for(int i=0;i<3;i++) if(cost[i]>0) cycles=Math.min(cycles,Math.max(0,k.treasury.balance[i]-k.treasury.debt[i]-k.treasury.accrued[i])/cost[i]);
        return Double.isInfinite(cycles)?"No recurring upkeep":"Approx. "+String.format(Locale.ROOT,"%.1f hours",cycles*interval/3600)+" of additional upkeep covered";
    }
    boolean tick() {
        long now=System.nanoTime();
        double seconds=(now-last)/1e9;
        if(seconds<=0) return true;
        var before=new HashMap<Kingdom,KingdomTreasury>();
        var logs=new HashMap<Kingdom,java.util.List<String>>();
        for(Kingdom k:manager.getKingdoms()) {
            if(k.getClaims().isEmpty()&&!k.treasury.unpaid()&&java.util.Arrays.stream(k.treasury.accrued).allMatch(v->v==0)) continue;
            before.put(k,k.treasury.copy());
            var t=before.get(k);
            k.treasury.advance(seconds,interval,cost(k));
            String paid="";
            for(int i=0;i<3;i++) if(t.balance[i]>k.treasury.balance[i]) paid+=(paid.isEmpty()?"":", ")+(t.balance[i]-k.treasury.balance[i])+" "+NAMES[i];
            if(!paid.isEmpty() || t.unpaid()!=k.treasury.unpaid()) {
                logs.put(k,k.activity());
                k.log("Upkeep: "+(paid.isEmpty()?"no payment":paid)+"; "+status(k));
            }
        }
        if(!before.isEmpty()&&!plugin.saveKingdoms()) {
            before.forEach((k,t)->k.treasury.restore(t));
            logs.forEach(Kingdom::restoreActivity);
            return false;
        }
        last=now;
        before.forEach((k,t)->{for(int i=0;i<3;i++)plugin.recordStat("resources.upkeep."+ITEMS[i].name(),Math.max(0,t.balance[i]-k.treasury.balance[i]));});
        before.forEach((k,t)->{
            if(t.unpaid()!=k.treasury.unpaid() || (t.overdue<86400&&k.treasury.overdue>=86400) || (t.overdue<claimGrace&&k.treasury.overdue>=claimGrace) || (t.overdue<protectionGrace&&k.treasury.overdue>=protectionGrace)) {
                for(var id:k.getMembers()) { Player p=plugin.getServer().getPlayer(id); if(p!=null) p.sendMessage("Kingdom upkeep: "+status(k)); }
            } else if (k.treasury.elapsed < t.elapsed && !k.treasury.unpaid()) {
                double[] cost=cost(k);
                boolean low=false;
                for(int i=0;i<3;i++) if(cost[i]>0 && k.treasury.balance[i]<Math.floor(cost[i]+k.treasury.debt[i]+1e-9)) low=true;
                if(low) for(var id:k.getMembers()) { Player p=plugin.getServer().getPlayer(id); if(p!=null) p.sendMessage("Kingdom treasury is low. Use /kingdom to deposit resources."); }
            }
        });
        return true;
    }
    String transfer(Player p,Kingdom k,int resource,boolean deposit,int amount) {
        if(!k.hasPermission(p.getUniqueId(),deposit?KingdomPermission.DEPOSIT_RESOURCES:KingdomPermission.WITHDRAW_RESOURCES)) return "Permission required.";
        if(!tick()) return "Could not save upkeep.";
        var t=k.treasury;
        var before=t.copy();
        var inv=p.getInventory();
        ItemStack[] old=inv.getStorageContents();
        ItemStack[] snapshot=java.util.Arrays.stream(old).map(s->s==null?null:s.clone()).toArray(ItemStack[]::new);
        int moved=0;
        if(deposit) {
            for(int i=0;i<old.length;i++) {
                ItemStack s=old[i];
                if(s==null || s.getType().isAir()) continue;
                int unit=s.getType()==ITEMS[resource]?1:s.getType()==BLOCKS[resource]?9:0;
                if(unit==0 || !s.isSimilar(new ItemStack(s.getType()))) continue;
                int take=Math.min(s.getAmount(),(amount-moved)/unit);
                if(take<=0) continue;
                moved+=take*unit;
                if(take==s.getAmount()) old[i]=null; else { s=s.clone(); s.setAmount(s.getAmount()-take); old[i]=s; }
            }
            if(moved==0) return "No matching resources for this deposit. Use Deposit All for blocks.";
            if(t.balance[resource]>Long.MAX_VALUE-moved) return "Treasury is full.";
            inv.setStorageContents(old);
            t.balance[resource]+=moved;
            t.settle();
        } else {
            int count=(int)Math.min(amount,t.balance[resource]);
            if(count==0) return "No resources available.";
            while(count>0) {
                int stack=Math.min(64,count);
                var left=inv.addItem(new ItemStack(ITEMS[resource],stack));
                int added=stack-left.values().stream().mapToInt(ItemStack::getAmount).sum();
                moved+=added; count-=stack;
                if(added<stack) break;
            }
            if(moved==0) return "Your inventory is full.";
            t.balance[resource]-=moved;
        }
        var logBefore=k.activity();
        k.log(p.getName()+(deposit?" deposited ":" withdrew ")+moved+" "+NAMES[resource]);
        if(deposit) {
            String paid="";
            for(int i=0;i<3;i++) {
                long payment=before.balance[i]+(i==resource?moved:0)-t.balance[i];
                if(payment>0) paid+=(paid.isEmpty()?"":", ")+payment+" "+NAMES[i];
            }
            if(!paid.isEmpty()) k.log("Outstanding upkeep paid: "+paid);
        }
        if(!plugin.saveKingdoms()) { k.restoreActivity(logBefore); t.restore(before); inv.setStorageContents(snapshot); return "Could not save transaction."; }
        if(deposit)for(int i=0;i<3;i++)plugin.recordStat("resources.upkeep."+ITEMS[i].name(),Math.max(0,before.balance[i]+(i==resource?moved:0)-t.balance[i]));
        return (deposit?"Deposited ":"Withdrew ")+moved+" "+NAMES[resource]+".";
    }
}
