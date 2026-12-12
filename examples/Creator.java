import com.clickambassador.ClickAmbassador;
import com.clickambassador.models.CreatorBalance;
import com.clickambassador.models.CreatorCampaign;
import com.clickambassador.models.CreatorMarketplaceCampaign;
import com.clickambassador.models.Me;
import com.clickambassador.params.MarketplaceCampaignsSearchParams;

/** Acting as a creator. Needs CLICKAMBASSADOR_API_KEY=ca_cre_... Run: ./gradlew example -Pname=Creator */
public final class Creator {
  public static void main(String[] args) {
    ClickAmbassador client = ClickAmbassador.fromEnv();

    Me me = client.me().get();
    System.out.printf("Acting as creator %s%n", me.creator().username());

    System.out.println("Campaigns you could join:");
    for (CreatorMarketplaceCampaign campaign : client.marketplace().campaigns()
        .search(MarketplaceCampaignsSearchParams.builder().availableOnly(true).limit(5).build()).data()) {
      System.out.printf("  %s by %s%n", campaign.name(), campaign.orgName());
    }

    System.out.println("Campaigns you are in:");
    for (CreatorCampaign campaign : client.creator().campaigns().listAll()) {
      System.out.printf("  %s%n", campaign);
    }

    CreatorBalance balance = client.creator().balance().get();
    System.out.printf("Available: %d cents (pending %d)%n", balance.availableCents(), balance.pendingCents());
  }
}
