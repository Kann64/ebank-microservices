import {Component, inject} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {HttpClient, HttpDownloadProgressEvent, HttpEventType} from '@angular/common/http';
import {map, Observable} from 'rxjs';
import {AsyncPipe} from '@angular/common';
import {MarkdownComponent} from 'ngx-markdown';
import {LoadingService} from '../services/loading';

@Component({
  selector: 'app-bot-ui',
  imports: [
    FormsModule,
    AsyncPipe,
    MarkdownComponent
  ],
  templateUrl: './bot-ui.html',
  styleUrl: './bot-ui.css',
})
export class BotUi {
  query: any;
  http = inject(HttpClient);
  response$!: Observable<any>
  conversationId = 1;
  public loadService = inject(LoadingService);

  protected askAgent() {
    this.response$=this.http.get("http://localhost:9999/EBANK-BOT/chat" , {params : {query : this.query , conversationId : this.conversationId} , responseType: 'text'});

  }

  protected askAgentStream() {
    this.response$=this.http.get("http://localhost:9999/EBANK-BOT/chatStream" , {params : {query : this.query , conversationId : this.conversationId} , responseType: 'text' , observe : 'events' , reportProgress: true})
      .pipe(
        map(event => {
          switch(event.type){
            case HttpEventType.Sent:
              return {'type' : 'sent'}
            case HttpEventType.DownloadProgress:
              return {type: 'Response' , content : (event as HttpDownloadProgressEvent).partialText}

            case HttpEventType.Response:
              return {type: 'Response' , content : event.body}
            default: return  {type : "Other" , data : event}
          }
        })
      );

  }
}
