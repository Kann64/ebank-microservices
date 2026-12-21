import { Routes } from '@angular/router';
import {Accounts} from './accounts/accounts';
import {AccountDetail} from './accounts/account-detail/account-detail';
import {BotUi} from './bot-ui/bot-ui';
import {Home} from './home/home';
import {requireRole} from './auth/role.guard';
import {MyCredits} from './credits/my-credits/my-credits';
import {NewCredit} from './credits/new-credit/new-credit';
import {CreditRequests} from './credits/credit-requests/credit-requests';
import {Dashboard} from './credits/dashboard/dashboard';
import {OperationStatsPage} from './operation-stats/operation-stats';
import {TelegramLink} from './telegram-link/telegram-link';

export const routes: Routes = [
  {path: "" , component : Home, pathMatch : "full"},
  {path: "my-credits" , component : MyCredits, canActivate : [requireRole('CLIENT')]},
  {path: "my-credits/new" , component : NewCredit, canActivate : [requireRole('CLIENT')]},
  {path: "telegram" , component : TelegramLink, canActivate : [requireRole('CLIENT')]},
  {path: "credit-requests" , component : CreditRequests, canActivate : [requireRole('CONSEILLER')]},
  {path: "dashboard" , component : Dashboard, canActivate : [requireRole('CONSEILLER')]},
  {path: "operation-stats" , component : OperationStatsPage, canActivate : [requireRole('CONSEILLER')]},
  {path: "accounts" , component : Accounts, canActivate : [requireRole('CONSEILLER')]},
  {path: "accounts/:id" , component : AccountDetail, canActivate : [requireRole('CONSEILLER')]},
  {path: "bot-ui" , component : BotUi, canActivate : [requireRole('CONSEILLER')]}
];
