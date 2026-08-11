const now = Date.now()
export const vehicles = [
  { id: 101, brand: 'Toyota', series: 'Camry', model: '2.5G 豪华版', listedPrice: 219800, status: 'PUBLISHED', version: 3 },
  { id: 102, brand: 'BMW', series: '3 Series', model: '325Li M 运动套装', listedPrice: 329900, status: 'PUBLISHED', version: 2 },
  { id: 103, brand: 'Tesla', series: 'Model 3', model: '后轮驱动版', listedPrice: 235500, status: 'PUBLISHED', version: 1 },
  { id: 104, brand: 'BYD', series: '汉', model: 'DM-i 荣耀版', listedPrice: 189800, status: 'DRAFT', version: 4 },
  { id: 105, brand: 'Toyota', series: 'RAV4', model: '双擎四驱旗舰版', listedPrice: 263800, status: 'DRAFT', version: 1 },
  { id: 106, brand: 'BMW', series: 'X3', model: 'xDrive30i 尊享型', listedPrice: 449900, status: 'PUBLISHED', version: 2 },
]
export const preowned = [
  { id: 201, brand: 'Toyota', series: 'Camry', model: '2022款 2.5G', listedPrice: 128000, mileageKm: 48600, conditionSummary: '一手车，保养记录完整，结构件未见异常', inspectionReport: { conclusion: '车况良好', structure: '未见异常', inspectedAt: '2026-07-28' }, status: 'PUBLISHED', version: 4 },
  { id: 202, brand: 'BMW', series: '3 Series', model: '2021款 325Li', listedPrice: 176800, mileageKm: 53200, conditionSummary: '外观少量补漆，动力系统检测正常', inspectionReport: { conclusion: '建议零售', structure: '未见异常', inspectedAt: '2026-07-24' }, status: 'PUBLISHED', version: 2 },
  { id: 203, brand: 'Tesla', series: 'Model 3', model: '2023款 后轮驱动', listedPrice: 159900, mileageKm: 28100, conditionSummary: '电池健康度良好，无重大事故记录', status: 'PUBLISHED', version: 3 },
  { id: 204, brand: 'BYD', series: '汉', model: '2022款 DM-i', listedPrice: 139800, mileageKm: 41200, conditionSummary: '全程店保，内饰整洁', status: 'DRAFT', version: 1 },
]
export const auctions = [
  { id: 301, auctionNo: 'A20260805001', preOwnedVehicleId: 201, organizationId: 11, auctionType: 'ENGLISH', startingPrice: 100000, reservePrice: 108000, minIncrement: 1000, currentPrice: 113000, startAt: new Date(now-30*60000).toISOString(), endAt: new Date(now+52*60000).toISOString(), extensionThresholdSeconds: 60, extensionSeconds: 180, status: 'RUNNING', bidVersion: 42, version: 5, leading: false },
  { id: 302, auctionNo: 'A20260805002', preOwnedVehicleId: 202, organizationId: 12, auctionType: 'ENGLISH', startingPrice: 145000, minIncrement: 1000, currentPrice: 151000, startAt: new Date(now-10*60000).toISOString(), endAt: new Date(now+96*60000).toISOString(), extensionThresholdSeconds: 60, extensionSeconds: 180, status: 'RUNNING', bidVersion: 7, version: 3, leading: false },
  { id: 303, auctionNo: 'A20260806001', preOwnedVehicleId: 203, organizationId: 11, auctionType: 'ENGLISH', startingPrice: 132000, minIncrement: 2000, currentPrice: 132000, startAt: new Date(now+26*3600000).toISOString(), endAt: new Date(now+27*3600000).toISOString(), extensionThresholdSeconds: 60, extensionSeconds: 180, status: 'SCHEDULED', bidVersion: 0, version: 2, leading: false },
]
export const organizationTree = [
  { id: 10, name: '华南汽车集团', orgType: 'CLUSTER', status: 'ACTIVE', version: 6, children: [
    { id: 11, name: '深圳南山门店', orgType: 'STORE', status: 'ACTIVE', version: 3, children: [] },
    { id: 12, name: '广州天河门店', orgType: 'STORE', status: 'ACTIVE', version: 2, children: [] },
  ] },
]
export const memberships = [
  { id: 501, userId: 1, username: 'admin', roles: [{ id: 1, name: '门店管理员' }], status: 'ACTIVE', version: 3 },
  { id: 502, userId: 8, username: 'sales.lin', roles: [{ id: 2, name: '销售顾问' }], status: 'ACTIVE', version: 1 },
  { id: 503, userId: 12, username: 'review.chen', roles: [{ id: 3, name: '车辆审核员' }], status: 'INACTIVE', version: 2 },
]
export const leads = [
  { id: 601, leadNo: 'L20260805001', name: '王先生', phoneMasked: '138****4218', intention: '新车询价 · Camry', status: 'NEW', createdAt: new Date(now-3600000).toISOString(), version: 1 },
  { id: 602, leadNo: 'L20260804008', name: '陈女士', phoneMasked: '186****1093', intention: '二手车预约 · BMW 3 Series', status: 'CONTACTED', createdAt: new Date(now-26*3600000).toISOString(), version: 3 },
  { id: 603, leadNo: 'L20260803021', name: '李先生', phoneMasked: '139****7732', intention: '新车到店 · Model 3', status: 'VISITED', createdAt: new Date(now-48*3600000).toISOString(), version: 4 },
]
export const catalogResources = [
  { name:'新车',code:'vehicle',actions:[{name:'读取',code:'vehicle:read',riskLevel:'低'},{name:'创建',code:'vehicle:create',riskLevel:'中'},{name:'审核',code:'vehicle:review',riskLevel:'高'}],fields:[{name:'成本价',code:'costPrice',sensitivity:'机密',maskRule:'REMOVE'}],relations:[{source:'organization',type:'OWNS',target:'vehicle'}],mappings:[{method:'GET',path:'/vehicles',route:'/vehicles'}] },
  { name:'二手车车源',code:'preowned',actions:[{name:'读取',code:'preowned:read',riskLevel:'低'},{name:'更新',code:'preowned:update',riskLevel:'高'}],fields:[{name:'VIN',code:'vin',sensitivity:'敏感',maskRule:'PARTIAL'}],relations:[{source:'organization',type:'OWNS',target:'preowned'}],mappings:[{method:'GET',path:'/pre-owned-vehicles',route:'/pre-owned-vehicles'}] },
  { name:'销售线索',code:'sales_lead',actions:[{name:'读取',code:'sales_lead:read',riskLevel:'中'},{name:'分配',code:'sales_lead:assign',riskLevel:'高'}],fields:[{name:'手机号',code:'phone',sensitivity:'敏感',maskRule:'PHONE'}],relations:[{source:'member',type:'ASSIGNED_TO',target:'sales_lead'}],mappings:[{method:'GET',path:'/leads',route:'/dealer/leads'}] },
]
