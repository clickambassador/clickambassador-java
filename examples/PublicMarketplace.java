import com.clickambassador.ClickAmbassador;
import com.clickambassador.models.CreatorLevelRequirement;
import com.clickambassador.models.PublicCampaignCard;
import com.clickambassador.params.PublicCampaignsListParams;

/** The public marketplace, with no token at all. Run: ./gradlew example -Pname=PublicMarketplace */
public final class PublicMarketplace {
  public static void main(String[] args) {
    ClickAmbassador client = ClickAmbassador.fromEnv();

    System.out.println("Open campaigns:");
    int shown = 0;
    for (PublicCampaignCard campaign :
        client.publicApi().campaigns().listAll(PublicCampaignsListParams.builder().sort("newest").build())) {
      System.out.printf("  %s by %s (%s)%n", campaign.name(), campaign.orgName(), campaign.type());
      if (++shown == 10) {
        break;
      }
    }
    if (shown == 0) {
      System.out.println("  none right now");
    }

    System.out.println("Creator levels:");
    for (CreatorLevelRequirement level : client.publicApi().levels().list().levels()) {
      System.out.printf("  %s: %s%n", level.label(), level.summary());
    }
  }
}
