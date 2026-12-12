import com.clickambassador.ClickAmbassador;
import com.clickambassador.RequestOptions;
import com.clickambassador.errors.ApiException;
import com.clickambassador.models.Campaign;
import com.clickambassador.models.CampaignSummary;
import com.clickambassador.models.Me;
import com.clickambassador.params.CampaignsListParams;

/**
 * Acting inside an organization. Needs CLICKAMBASSADOR_API_KEY=ca_org_... Run: ./gradlew example -Pname=Business
 *
 * <p>Changes nothing: publishing is only a dry run.
 */
public final class Business {
  public static void main(String[] args) {
    ClickAmbassador client = ClickAmbassador.fromEnv();

    Me me = client.me().get();
    System.out.printf("Acting as %s in %s (%s)%n",
        me.user().email(), me.organization().name(), me.organization().role());

    for (CampaignSummary campaign : client.campaigns().listAll()) {
      // Money is integer cents next to a currency.
      System.out.printf("  %s [%s]: %d of %d %s cents spent%n", campaign.name(), campaign.status(),
          campaign.spendCents(), campaign.budgetCents(), campaign.currency());
    }

    for (CampaignSummary draft :
        client.campaigns().list(CampaignsListParams.builder().status("draft").limit(1).build()).data()) {
      try {
        Campaign published = client.campaigns().publish(draft.id(), RequestOptions.dryRun());
        System.out.printf("Publishing \"%s\" would make it %s%n", published.name(), published.status());
      } catch (ApiException e) {
        System.out.printf("\"%s\" is not ready: %s (%s) %s%n", draft.name(), e.getMessage(), e.code(), e.details());
      }
    }
  }
}
