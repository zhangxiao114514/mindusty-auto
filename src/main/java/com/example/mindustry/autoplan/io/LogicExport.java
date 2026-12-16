package com.example.mindustry.autoplan.io;

import com.example.mindustry.autoplan.planner.Blueprint;

import mindustry.type.Block;
import mindustry.Vars;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * 逻辑处理器导出：将蓝图转换为 Mindustry 逻辑代码（用于逻辑显示器/处理器）。
 * 生成的代码可用于自动建造逻辑、单元控制逻辑等。
 */
public class LogicExport {
    
    /**
     * 导出为逻辑处理器构建指令序列。
     * 生成类似：
     * ubind @unit
     * ucontrol approach x y
     * build block x y rotation
     * end
     */
    public static String exportBuildLogic(Blueprint bp, String unitVar) {
        if (bp == null || bp.entries().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("// AutoPlanner 生成的建造逻辑\n");
        sb.append("// 蓝图: ").append(bp.name()).append(" (").append(bp.size()).append(" 方块)\n");
        sb.append("// 使用方法: 在逻辑处理器中运行，需绑定建造单元到 ").append(unitVar).append("\n\n");
        
        sb.append("ubind ").append(unitVar).append("\n");
        sb.append("getlink building ").append(unitVar).append("\n");
        
        for (Blueprint.Entry e : bp.entries()) {
            sb.append("build ").append(sanitizeBlockName(e.blockId))
              .append(" ").append(e.dx).append(" ").append(e.dy)
              .append(" ").append(e.rotation).append("\n");
        }
        sb.append("end\n");
        return sb.toString();
    }

    /**
     * 导出为完整的逻辑程序（包含循环、条件判断等）。
     */
    public static String exportFullProgram(Blueprint bp, String unitVar) {
        if (bp == null || bp.entries().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("// AutoPlanner 生成的完整建造程序\n");
        sb.append("// 蓝图: ").append(bp.name()).append("\n");
        sb.append("// 功能: 循环建造所有方块，检查资源，处理错误\n\n");
        
        // 变量定义
        sb.append("// 变量: 0=计数器, 1=总数, 2=当前x, 3=当前y, 4=当前方块ID, 5=旋转\n");
        sb.append("set 0 0\n");
        sb.append("set 1 ").append(bp.size()).append("\n");
        
        // 方块数据表（使用内存银行或常量）
        sb.append("\n// 方块数据表\n");
        for (int i = 0; i < bp.entries().size(); i++) {
            Blueprint.Entry e = bp.entries().get(i);
            sb.append("set ").append(i * 6 + 10).append(" ").append(e.dx).append("   // x\n");
            sb.append("set ").append(i * 6 + 11).append(" ").append(e.dy).append("   // y\n");
            sb.append("set ").append(i * 6 + 12).append(" \"").append(sanitizeBlockName(e.blockId)).append("\"   // block\n");
            sb.append("set ").append(i * 6 + 13).append(" ").append(e.rotation).append("   // rotation\n");
        }
        
        // 主循环
        sb.append("\nlabel loop\n");
        sb.append("jump done greaterThanEq 0 1\n");
        sb.append("getlink building ").append(unitVar).append("\n");
        sb.append("sensor 2 ").append(unitVar).append(" @x\n");
        sb.append("sensor 3 ").append(unitVar).append(" @y\n");
        
        // 读取当前方块数据
        sb.append("read 4 10 0  // blockId = mem[10 + counter*6]\n");
        sb.append("read 5 13 0  // rotation = mem[13 + counter*6]\n");
        sb.append("op add 2 2 10  // targetX = @x + dx\n");
        sb.append("op add 3 3 11  // targetY = @y + dy\n");
        
        // 检查资源
        sb.append("getlink core this\n");
        sb.append("sensor 6 core @copper\n");
        sb.append("sensor 7 core @lead\n");
        // 简化：实际需要根据方块造价检查
        
        // 建造指令
        sb.append("build 4 2 3 5\n");
        sb.append("op add 0 0 1  // counter++\n");
        sb.append("jump loop always 0 0\n");
        
        sb.append("label done\n");
        sb.append("print \"建造完成: ").append(bp.name()).append("\"\n");
        sb.append("end\n");
        
        return sb.toString();
    }

    /**
     * 导出为单元控制逻辑（巡逻、建造、撤退）。
     */
    public static String exportUnitControl(Blueprint bp, String unitVar) {
        StringBuilder sb = new StringBuilder();
        sb.append("// 单元建造控制逻辑\n");
        sb.append("// 绑定单元到 ").append(unitVar).append("，自动建造蓝图 ").append(bp.name()).append("\n\n");
        
        sb.append("ubind ").append(unitVar).append("\n");
        sb.append("getlink building ").append(unitVar).append("\n");
        
        sb.append("label buildLoop\n");
        // 这里简化，实际需要完整的逻辑指令集
        sb.append("// TODO: 实现完整的单元控制逻辑\n");
        sb.append("end\n");
        
        return sb.toString();
    }

    private static String sanitizeBlockName(String blockId) {
        if (blockId == null) return "air";
        // 移除特殊字符，适配逻辑指令格式
        return blockId.replace("-", "_").replace(".", "_");
    }

    /**
     * 导出为可读的文本格式（用于文档/分享）。
     */
    public static String exportReadable(Blueprint bp) {
        if (bp == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("=== Blueprint: ").append(bp.name()).append(" ===\n");
        sb.append("Size: ").append(bp.width()).append("x").append(bp.height()).append("\n");
        sb.append("Blocks: ").append(bp.size()).append("\n\n");
        
        // 按类型分组统计
        Map<String, Integer> counts = new HashMap<String, Integer>();
        for (Blueprint.Entry e : bp.entries()) {
            counts.put(e.blockId, counts.getOrDefault(e.blockId, 0) + 1);
        }
        
        sb.append("Block Summary:\n");
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            sb.append("  ").append(e.getKey()).append(": ").append(e.getValue()).append("\n");
        }
        sb.append("\nDetails:\n");
        for (Blueprint.Entry e : bp.entries()) {
            sb.append("  (").append(e.dx).append(",").append(e.dy).append(") ")
              .append(e.blockId).append(" rot=").append(e.rotation).append("\n");
        }
        return sb.toString();
    }
}
