import {generateService} from '@umijs/openapi';
//自动生成API请求函数
generateService({
    requestLibPath: "import request from '@/request'",
    schemaPath: 'http://localhost:18081/api/v3/api-docs',
    servicePath: './src',
})

