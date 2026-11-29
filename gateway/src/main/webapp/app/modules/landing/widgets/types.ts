import type { IAppCard } from 'app/shared/model/app-card.model';

import type { WidgetPlacement } from '../widget-rail';

/** Props every lazy widget body receives; bodies ignore what they do not need. */
export interface WidgetBodyProps {
  placement: WidgetPlacement;
  cards: IAppCard[];
}
