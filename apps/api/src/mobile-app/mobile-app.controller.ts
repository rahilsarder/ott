import { Controller, Get, Header, NotFoundException } from '@nestjs/common';
import type { AndroidAppInfo } from '@ott/shared';
import { Public } from '../auth/auth.decorators';
import { MobileAppService } from './mobile-app.service';

@Public()
@Controller('mobile-app')
export class MobileAppController {
  constructor(private readonly mobileApp: MobileAppService) {}

  /** No caching: a publish must be visible to the /app page immediately. */
  @Get('android')
  @Header('Cache-Control', 'no-store')
  async android(): Promise<AndroidAppInfo> {
    const info = await this.mobileApp.latestAndroid();
    if (!info) throw new NotFoundException('No Android app has been published yet');
    return info;
  }
}
