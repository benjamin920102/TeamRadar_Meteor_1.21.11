package tw.teamradar;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
public class TeamRadarAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Team Radar");
    @Override public void onInitialize() { Modules.get().add(new TeamRadar()); }
    @Override public void onRegisterCategories() { Modules.registerCategory(CATEGORY); }
    @Override public String getPackage() { return "tw.teamradar"; }
}
